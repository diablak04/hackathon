package com.smarthub.backend.ws;

import com.smarthub.backend.ai.WakeWordService;
import com.smarthub.backend.household.HubSessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /ws/wake - ciagly dzwiek z mikrofonu tabletu do openWakeWord.
 * Tablet: tekst {"type":"SESSION","text":"<bilet Face ID>"}, potem binarnie PCM 16-bit 16 kHz mono.
 * Serwer: {"type":"WAKE_READY","label":"Hey Jarvis"} | {"type":"WAKE","score":0.97} | {"type":"WAKE_UNAVAILABLE"}.
 * Dzwiek trafia do modelu dopiero przy waznym bilecie (odblokowany hub) i nigdzie nie jest zapisywany.
 */
@Component
public class WakeWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(WakeWebSocketHandler.class);

    private final WakeWordService wake;
    private final HubSessionService sessions;
    private final ObjectMapper json;
    private final Map<String, WebSocketSession> open = new ConcurrentHashMap<>();

    public WakeWebSocketHandler(WakeWordService wake, HubSessionService sessions, ObjectMapper json) {
        this.wake = wake;
        this.sessions = sessions;
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        WebSocketSession s = new ConcurrentWebSocketSessionDecorator(raw, 5_000, 64 * 1024);
        if (!wake.available()) {
            s.sendMessage(new TextMessage("{\"type\":\"WAKE_UNAVAILABLE\"}"));
            s.close(CloseStatus.NORMAL);
            return;
        }
        open.put(raw.getId(), s);
        log.info("Nasluch {}: polaczono z {}", raw.getId().substring(0, 6), raw.getRemoteAddress());
        s.sendMessage(new TextMessage(json.writeValueAsString(Map.of("type", "WAKE_READY", "label", wake.label()))));
    }

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage message) {
        WebSocketSession s = open.get(raw.getId());
        if (s == null) return;
        try {
            JsonNode m = json.readTree(message.getPayload());
            if (!"SESSION".equals(m.path("type").asString(""))) return;
            String token = m.path("text").asString("");
            boolean valid = !token.isBlank() && sessions.get(token).isPresent();
            log.info("Nasluch {}: bilet {}", raw.getId().substring(0, 6), token.isBlank() ? "BRAK (hub zablokowany)" : valid ? "OK - slucham" : "NIEWAZNY - dzwiek ignorowany");
            s.sendMessage(new TextMessage("{\"type\":\"WAKE_SESSION\",\"ok\":" + valid + "}"));
            if (valid && !Boolean.TRUE.equals(s.getAttributes().get("streaming"))) {
                s.getAttributes().put("streaming", true);
                wake.open(raw.getId(), score -> notifyWake(s, score));
            }
        } catch (Exception e) {
            log.debug("wake ws: {}", e.getMessage());
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession raw, BinaryMessage message) throws Exception {
        WebSocketSession s = open.get(raw.getId());
        if (s == null || !Boolean.TRUE.equals(s.getAttributes().get("streaming"))) return;
        byte[] pcm = new byte[message.getPayloadLength()];
        message.getPayload().get(pcm);
        if (!wake.feed(raw.getId(), pcm)) s.close(CloseStatus.SERVICE_RESTARTED); // tablet polaczy sie ponownie
    }

    private void notifyWake(WebSocketSession s, double score) {
        try {
            if (s.isOpen()) s.sendMessage(new TextMessage("{\"type\":\"WAKE\",\"score\":" + score + "}"));
        } catch (Exception e) {
            log.debug("wake notify: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        if (open.remove(raw.getId()) != null) log.info("Nasluch {}: rozlaczono ({})", raw.getId().substring(0, 6), status.getCode());
        wake.close(raw.getId());
    }
}
