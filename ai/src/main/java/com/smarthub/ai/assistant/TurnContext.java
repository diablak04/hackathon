package com.smarthub.ai.assistant;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Jedna tura rozmowy: kto mowi (z rozpoznawania twarzy), co powiedzial i co AI w jej trakcie faktycznie zrobilo.
 * role: "dorosly" | "dziecko"; userName == null = gosc.
 */
public record TurnContext(String userName, String role, String room, String command, String source,
                          List<Done> done, List<String> denied) {

    /** Wykonana czynnosc: kind = now | automation | cancel. */
    public record Done(String kind, String deviceId, Boolean on, Integer value, String automationId, String summary) {
    }

    public static TurnContext of(String userName, String role, String room, String command, String source) {
        String name = userName == null || userName.isBlank() ? null : userName.trim();
        String r = "dziecko".equalsIgnoreCase(role) ? "dziecko" : "dorosly";
        return new TurnContext(name, r, room == null || room.isBlank() ? "Salon" : room, command, source,
                new CopyOnWriteArrayList<>(), new CopyOnWriteArrayList<>());
    }

    public static TurnContext anonymous(String command) {
        return of(null, null, null, command, "ai");
    }

    public TurnContext withSource(String s) {
        return new TurnContext(userName, role, room, command, s, done, denied);
    }

    /** Gosc traktowany jak dorosly. */
    public boolean adult() {
        return !"dziecko".equals(role);
    }

    public String actorLabel() {
        return "AI" + (userName != null ? " (" + userName + ")" : " (gość)");
    }
}
