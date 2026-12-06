package com.smarthub.backend.household;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bilety sesji huba. Wydaje je WYLACZNIE serwer po rozpoznaniu twarzy ({@code /identify}),
 * wiec przegladarka nie moze podac sie za kogos innego.
 *
 * <p>Bilet zyje krotko (domyslnie 90 s) i jest odswiezany przy kazdym kolejnym rozpoznaniu -
 * gdy kamera przestanie widziec domownika, bilet sam wygasa i hub sie blokuje.
 * Trzymane w pamieci: restart backendu = wszyscy musza spojrzec w kamere ponownie.
 */
@Service
public class HubSessionService {

    /** Kto stoi przed hubem: {@code present} = wszyscy (ich prawa sie przecinaja), {@code primary} = w czyim imieniu. */
    public record HubSession(String token, List<UUID> present, UUID primary, Instant expiresAt) {
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, HubSession> sessions = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration ttl;

    public HubSessionService(Clock clock, @Value("${hub.household.session-ttl-seconds:90}") long ttlSeconds) {
        this.clock = clock;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    /** Otwiera nowy bilet albo odswieza istniejacy (ten sam token) z aktualnym skladem osob. */
    public HubSession open(List<UUID> present, UUID primary, String existingToken) {
        sweep();
        String token = existingToken != null && get(existingToken).isPresent() ? existingToken : newToken();
        HubSession s = new HubSession(token, List.copyOf(present), primary, clock.instant().plus(ttl));
        sessions.put(token, s);
        return s;
    }

    public Optional<HubSession> get(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        HubSession s = sessions.get(token);
        if (s == null) return Optional.empty();
        if (!s.expiresAt().isAfter(clock.instant())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(s);
    }

    public void close(String token) {
        if (token != null) sessions.remove(token);
    }

    /** Usuniecie osoby albo zmiana roli = jej bilety przestaja dzialac od razu. */
    public void closeAllWith(UUID memberId) {
        sessions.values().removeIf(s -> s.present().contains(memberId));
    }

    private void sweep() {
        Instant now = clock.instant();
        sessions.values().removeIf(s -> !s.expiresAt().isAfter(now));
    }

    private String newToken() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
