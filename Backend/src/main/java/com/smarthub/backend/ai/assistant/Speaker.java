package com.smarthub.backend.ai.assistant;

import java.util.List;
import java.util.UUID;

/**
 * Kto stoi przed hubem - wylacznie z biletu Face ID (X-Hub-Session).
 * memberId/name/role = osoba glowna (w czyim imieniu), present = wszyscy (ich prawa sie przecinaja).
 * Pusta lista present = hub zablokowany.
 */
public record Speaker(UUID memberId, String name, String role, List<UUID> present) {

    public static final Speaker LOCKED = new Speaker(null, null, null, List.of());

    public Speaker {
        present = present == null ? List.of() : List.copyOf(present);
    }

    /** Jedna osoba sama przed hubem. */
    public static Speaker alone(UUID memberId, String name, String role) {
        return new Speaker(memberId, name, role, List.of(memberId));
    }
}
