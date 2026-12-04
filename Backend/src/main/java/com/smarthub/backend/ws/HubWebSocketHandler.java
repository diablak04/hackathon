package com.smarthub.backend.ws;

import com.smarthub.backend.ai.VoicePipelineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class HubWebSocketHandler extends AbstractWebSocketHandler {

    private final VoicePipelineService voicePipeline;
    private final HubBroadcaster broadcaster;
    private final ObjectMapper objectMapper;
    private final Map<String, ClientSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession rawSession) {
        WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(
                rawSession, 5_000, 512 * 1024
        );
        ClientSession session = new ClientSession(safeSession, objectMapper);
        sessions.put(rawSession.getId(), session);
        broadcaster.register(session);
        log.info("Client connected: {}", rawSession.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession rawSession, TextMessage message) {
        ClientSession session = sessions.get(rawSession.getId());
        if (session == null) {
            return;
        }
        WsMessage.ClientEvent event = objectMapper.readValue(message.getPayload(), WsMessage.ClientEvent.class);
        if (event.type() == null) {
            return;
        }

        switch (event.type()) {
            case "AUDIO_START" -> session.startAudio(event.room());
            case "AUDIO_END" -> {
                byte[] pcmAudio = session.finishAndResetAudio();
                Thread.startVirtualThread(() -> voicePipeline.processAudioTurn(session, pcmAudio));
            }
            case "TEXT_QUERY" -> {
                if (event.room() != null && !event.room().isBlank()) {
                    session.startAudio(event.room());
                    session.finishAndResetAudio();
                }
                Thread.startVirtualThread(() -> voicePipeline.processTextTurn(session, event.text()));
            }
            case "CANCEL" -> session.cancelActiveResponse();
            // Frontend rozpoznal twarz (albo nikogo: user = null) - AI wie, kto mowi.
            case "USER" -> session.setUser(event.user(), event.role());
            default -> log.debug("Unhandled WebSocket event type: {}", event.type());
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession rawSession, BinaryMessage message) {
        ClientSession session = sessions.get(rawSession.getId());
        if (session != null && session.isRecording()) {
            session.appendAudioChunk(message.getPayload());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession rawSession, CloseStatus status) {
        ClientSession session = sessions.remove(rawSession.getId());
        if (session != null) {
            session.cancelActiveResponse();
            broadcaster.unregister(session);
        }
        log.info("Client disconnected: {} ({})", rawSession.getId(), status);
    }
}
