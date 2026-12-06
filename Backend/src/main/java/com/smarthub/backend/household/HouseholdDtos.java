package com.smarthub.backend.household;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Obiekty zwracane przez API pakietu household/. */
public final class HouseholdDtos {

    private HouseholdDtos() {
    }

    /** hasPin = rodzic ustawil PIN do zatwierdzania zgod (sam hash nigdy nie wychodzi z serwera). */
    public record MemberDto(String id, String name, String role, String roleLabel, boolean system,
                            long faces, boolean hasPin, String createdAt) {
        static MemberDto from(HouseholdMember m, long faces) {
            return new MemberDto(m.getId().toString(), m.getName(), m.getRole().name(), m.getRole().getLabel(),
                    m.isSystemAccount(), faces, m.getPinHash() != null, m.getCreatedAt().toString());
        }
    }

    /** Zgoda zatwierdzona PIN-em rodzica: kto zatwierdzil, na co, do kiedy i komu (osoby przed hubem bez tego prawa). */
    public record PinApproval(String approvedBy, String permission, String validUntil, List<String> grantedTo) {
    }

    /** Wynik sprawdzenia uprawnienia: czy wolno + powod po polsku (do odpowiedzi asystenta). */
    public record AccessDecision(boolean allowed, String reason) {
        static AccessDecision allow(String reason) {
            return new AccessDecision(true, reason);
        }

        static AccessDecision deny(String reason) {
            return new AccessDecision(false, reason);
        }
    }

    public record RecognizedFace(int faceIndex, String memberId, String name, String role, double similarity) {
    }

    /**
     * Wynik rozpoznania wszystkich twarzy w kadrze.
     * <ul>
     *   <li>{@code locked} - nikt uprawniony: ekran blokady</li>
     *   <li>{@code present} - osoby, ktorych prawa obowiazuja (znane twarze + ewentualnie gosc)</li>
     *   <li>{@code primary} - osoba, w imieniu ktorej dzialamy (powitanie, "moje zadania")</li>
     *   <li>{@code permissions} - czesc wspolna uprawnien wszystkich obecnych (najslabsza osoba wygrywa)</li>
     *   <li>{@code session} - bilet do naglowka X-Hub-Session (null przy blokadzie)</li>
     * </ul>
     */
    public record IdentifyResult(boolean locked, String reason, MemberDto primary, List<MemberDto> present,
                                 List<RecognizedFace> faces, int unknownFaces, boolean guestMode,
                                 Set<Permission> permissions, String session) {
        IdentifyResult withSession(String token) {
            return new IdentifyResult(locked, reason, primary, present, faces, unknownFaces, guestMode, permissions, token);
        }
    }

    public record GuestModeDto(boolean active, String until) {
    }

    public record AccessReport(MemberDto member, Map<Permission, AccessDecision> access,
                               Map<String, String> rules, List<String> grants) {
    }
}
