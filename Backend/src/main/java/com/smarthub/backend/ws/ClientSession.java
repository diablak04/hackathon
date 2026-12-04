package com.smarthub.backend.ws;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Per-connection state for a connected multi-platform hub display client.
 */
@Slf4j
public class ClientSession {

    private final WebSocketSession session;
    private final ObjectMapper objectMapper;
    private final ByteArrayOutputStream audioBuffer = new ByteArrayOutputStream();
    private final AtomicBoolean recording = new AtomicBoolean(false);
    private final AtomicReference<AtomicBoolean> activeTurnCancelled = new AtomicReference<>();

    @Getter
    private final String conversationId = UUID.randomUUID().toString();

    @Getter
    private volatile String room = "default";

    /** Domownik rozpoznany przez kamere na tym tablecie (null = gosc / nikogo). */
    @Getter
    private volatile String userName;
    /** "dorosly" albo "dziecko". */
    @Getter
    private volatile String userRole;

    public void setUser(String name, String role) {
        this.userName = name == null || name.isBlank() ? null : name.trim();
        this.userRole = "dziecko".equalsIgnoreCase(role) ? "dziecko" : "dorosly";
    }

    /** Gosc traktowany jak dorosly (dom bez rozpoznanych dzieci dziala normalnie). */
    public boolean isAdult() {
        return !"dziecko".equals(userRole);
    }

    public ClientSession(WebSocketSession session, ObjectMapper objectMapper) {
        this.session = session;
        this.objectMapper = objectMapper;
    }

    public void startAudio(String roomName) {
        if (roomName != null && !roomName.isBlank()) {
            this.room = roomName;
        }
        synchronized (audioBuffer) {
            audioBuffer.reset();
        }
        recording.set(true);
    }

    public boolean isRecording() {
        return recording.get();
    }

    public void appendAudioChunk(ByteBuffer payload) {
        byte[] bytes = new byte[payload.remaining()];
        payload.get(bytes);
        synchronized (audioBuffer) {
            audioBuffer.writeBytes(bytes);
        }
    }

    public byte[] finishAndResetAudio() {
        recording.set(false);
        synchronized (audioBuffer) {
            byte[] data = audioBuffer.toByteArray();
            audioBuffer.reset();
            return data;
        }
    }

    public AtomicBoolean newTurnCancellationFlag() {
        cancelActiveResponse();
        AtomicBoolean flag = new AtomicBoolean(false);
        activeTurnCancelled.set(flag);
        return flag;
    }

    public void cancelActiveResponse() {
        AtomicBoolean current = activeTurnCancelled.get();
        if (current != null) {
            current.set(true);
        }
    }

    public void sendState(String state) {
        sendJson(WsMessage.ServerEvent.state(state));
    }

    public void sendTranscript(String role, String text) {
        sendJson(WsMessage.ServerEvent.transcript(role, text));
    }

    public void sendAssistantChunk(String text) {
        sendJson(WsMessage.ServerEvent.assistantChunk(text));
    }

    public void sendUiCard(String cardType, Object payload) {
        sendJson(WsMessage.ServerEvent.uiCard(cardType, payload));
    }

    public void sendError(String message) {
        sendJson(WsMessage.ServerEvent.error(message));
    }

    public void sendAudioBinary(byte[] audioBytes) {
        if (!session.isOpen() || audioBytes == null || audioBytes.length == 0) {
            return;
        }
        try {
            session.sendMessage(new BinaryMessage(audioBytes));
        } catch (IOException e) {
            log.warn("Failed to send binary audio chunk to session {}", session.getId(), e);
        }
    }

    private void sendJson(WsMessage.ServerEvent event) {
        if (!session.isOpen()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(event);
            session.sendMessage(new TextMessage(json));
        } catch (Exception e) {
            log.warn("Failed to send WebSocket JSON event to session {}", session.getId(), e);
        }
    }
}
