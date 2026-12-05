package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HubSessionService.HubSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Jeden straznik dla WSZYSTKICH drog sterowania domem: przyciski (REST, WebSocket) i AI.
 * Bilet Face ID (X-Hub-Session) -> osoby przed hubem -> {@link HouseholdService#checkAll}.
 *
 * <p>{@code hub.security.require-session=false} (env HUB_REQUIRE_SESSION) wylacza sprawdzanie przyciskow -
 * tylko na czas podpinania Face ID we froncie. AI zawsze wymaga biletu.
 */
@Component
public class HubGuard {

    public static final String HEADER = "X-Hub-Session";
    static final String LOCKED = "Hub jest zablokowany – najpierw spójrz w kamerę.";

    private final HubSessionService sessions;
    private final HouseholdService household;
    private final boolean enforce;

    public HubGuard(HubSessionService sessions, HouseholdService household,
                    @Value("${hub.security.require-session:true}") boolean enforce) {
        this.sessions = sessions;
        this.household = household;
        this.enforce = enforce;
    }

    public boolean enforcing() {
        return enforce;
    }

    public Optional<HubSession> session(String token) {
        return token == null || token.isBlank() ? Optional.empty() : sessions.get(token);
    }

    /** permission == null = wystarczy byc rozpoznanym (np. wylaczenie TV, glosnosc). */
    public AccessDecision decide(String token, Permission permission) {
        if (!enforce) return new AccessDecision(true, "sprawdzanie wyłączone (hub.security.require-session=false)");
        Optional<HubSession> s = session(token);
        if (s.isEmpty()) return new AccessDecision(false, LOCKED);
        return permission == null ? new AccessDecision(true, "ok") : household.checkAll(s.get().present(), permission);
    }

    /** Jak decide, ale rzuca 401 (brak biletu) / 403 (brak prawa) - do kontrolerow REST. */
    public void require(String token, Permission permission) {
        AccessDecision d = decide(token, permission);
        if (d.allowed()) return;
        throw session(token).isEmpty() ? HouseholdException.unauthorized(d.reason()) : HouseholdException.forbidden(d.reason());
    }

    public Optional<java.util.UUID> memberIdByName(String name) {
        return household.findMemberIdByName(name);
    }

    /** Imie osoby glownej z biletu (null = brak biletu). */
    public String primaryName(String token) {
        return session(token).map(s -> household.getMember(s.primary()).name()).orElse(null);
    }

    /**
     * Jakie prawo jest potrzebne do zmiany urzadzenia. Wlaczenie telewizora = WATCH_TV, zeby limit godzin
     * dziecka nie dal sie obejsc przyciskiem zasilania; wylaczenie TV = CONTROL_DEVICES.
     */
    public static Permission forDevice(String type, boolean turningOn) {
        if ("lock".equals(type)) return Permission.CONTROL_LOCKS;
        if ("tv".equals(type) && turningOn) return Permission.WATCH_TV;
        return Permission.CONTROL_DEVICES;
    }
}
