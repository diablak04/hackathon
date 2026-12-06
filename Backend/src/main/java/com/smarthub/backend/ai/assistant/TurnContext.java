package com.smarthub.backend.ai.assistant;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Jedna tura rozmowy: kto stoi przed hubem (z biletu Face ID), co powiedzial i co AI w jej trakcie faktycznie zrobilo.
 *
 * <p>{@code present} = wszyscy przed hubem; uprawnienia sprawdza {@code HouseholdService.checkAll(present, ...)}.
 * Pusta lista = hub zablokowany (nikt nie zostal rozpoznany) - AI moze tylko rozmawiac.
 * {@code approvable} = odmowione uprawnienia, na ktore rodzic moze dac zgode PIN-em (np. WATCH_TV).
 * {@code role} = rola osoby glownej (OWNER/ADMIN/USER/CHILD/GUEST) - tylko do tonu odpowiedzi.
 */
public record TurnContext(UUID memberId, String userName, String role, List<UUID> present, String room, String command, String source,
                          List<Done> done, List<String> denied, List<String> approvable) {

    /** Wykonana czynnosc: kind = now | automation | cancel | media | task. */
    public record Done(String kind, String deviceId, Boolean on, Integer value, String automationId, String summary) {
    }

    public static TurnContext of(Speaker who, String room, String command, String source) {
        Speaker w = who == null ? Speaker.LOCKED : who;
        String name = w.name() == null || w.name().isBlank() ? null : w.name().trim();
        return new TurnContext(w.memberId(), name, w.role(), w.present(),
                room == null || room.isBlank() || room.equalsIgnoreCase("default") ? "Salon" : room, command, source,
                new CopyOnWriteArrayList<>(), new CopyOnWriteArrayList<>(), new CopyOnWriteArrayList<>());
    }

    public static TurnContext anonymous(String command) {
        return of(Speaker.LOCKED, null, command, "ai");
    }

    public TurnContext withSource(String s) {
        return new TurnContext(memberId, userName, role, present, room, command, s, done, denied, approvable);
    }

    public boolean locked() {
        return present.isEmpty();
    }

    public String actorLabel() {
        return "AI" + (userName != null ? " (" + userName + ")" : "");
    }
}
