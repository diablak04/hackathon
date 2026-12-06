package com.smarthub.backend.ws;

/**
 * WebSocket message contracts exchanged between multi-platform clients and Hub Core.
 */
public final class WsMessage {

    private WsMessage() {
    }

    public record ClientEvent(
            String type,
            String room,
            String format,
            String text,
            String deviceId,
            Boolean isOn,
            Integer value
    ) {
    }

    public record ServerEvent(
            String type,
            String state,
            String role,
            String text,
            String cardType,
            Object payload
    ) {
        public static ServerEvent state(String state) {
            return new ServerEvent("STATE", state, null, null, null, null);
        }

        public static ServerEvent transcript(String role, String text) {
            return new ServerEvent("TRANSCRIPT", null, role, text, null, null);
        }

        public static ServerEvent assistantChunk(String text) {
            return new ServerEvent("ASSISTANT_CHUNK", null, "assistant", text, null, null);
        }

        public static ServerEvent uiCard(String cardType, Object payload) {
            return new ServerEvent("UI_CARD", null, null, null, cardType, payload);
        }

        public static ServerEvent event(String type, Object payload) {
            return new ServerEvent(type, null, null, null, null, payload);
        }

        public static ServerEvent error(String message) {
            return new ServerEvent("ERROR", null, null, message, null, null);
        }
    }
}
