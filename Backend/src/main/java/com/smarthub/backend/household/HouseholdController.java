package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdDtos.AccessReport;
import com.smarthub.backend.household.HouseholdDtos.GuestModeDto;
import com.smarthub.backend.household.HouseholdDtos.IdentifyResult;
import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import com.smarthub.backend.household.HubSessionService.HubSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Domownicy, Face ID i uprawnienia.
 *
 * <p>Tozsamosc: naglowek {@value #SESSION} z biletem, ktory wydaje WYLACZNIE {@code POST /identify}
 * (po rozpoznaniu twarzy) albo {@code POST /setup} (pierwsze uruchomienie, pusty dom).
 * Przegladarka nie moze sama podac, kim jest.
 */
@RestController
@RequestMapping("/api/v1/household")
@RequiredArgsConstructor
public class HouseholdController {

    public static final String SESSION = "X-Hub-Session";

    private final HouseholdService household;
    private final HubSessionService sessions;

    public record SetupRequest(String name) {
    }

    public record SetupResponse(MemberDto member, String session) {
    }

    public record CreateMemberRequest(String name, Role role) {
    }

    public record RoleRequest(Role role) {
    }

    public record FaceRequest(float[] embedding, String model) {
    }

    /** {@code session} = poprzedni bilet do odswiezenia (opcjonalnie). */
    public record IdentifyRequest(List<float[]> faces, String model, String session) {
    }

    public record RuleRequest(String key, String value) {
    }

    public record PreferenceRequest(String key, String value) {
    }

    public record GrantRequest(Permission permission, int minutes) {
    }

    public record PinRequest(String pin) {
    }

    public record PinApprovalRequest(String pin, Permission permission, int minutes) {
    }

    public record GuestModeRequest(int minutes) {
    }

    public record SessionInfo(MemberDto primary, List<MemberDto> present, java.util.Set<Permission> permissions,
                              String expiresAt) {
    }

    // ---- pierwsze uruchomienie i Face ID

    /** Pusty dom: pierwsza osoba zostaje wlascicielem i od razu dostaje bilet (zeby dodac swoja twarz). */
    @PostMapping("/setup")
    public SetupResponse setup(@RequestBody SetupRequest body) {
        if (household.hasMembers()) {
            throw new HouseholdException(HttpStatus.CONFLICT, "Dom ma już właściciela – spójrz w kamerę.");
        }
        MemberDto owner = household.addMember(null, body.name(), Role.OWNER);
        UUID id = UUID.fromString(owner.id());
        return new SetupResponse(owner, sessions.open(List.of(id), id, null).token());
    }

    /**
     * Odciski wszystkich twarzy z kadru (od najwiekszej) -> kto jest przed hubem i co wolno.
     * Gdy ktos uprawniony jest w kadrze, w odpowiedzi jest bilet {@code session}; blokada = bilet uniewazniony.
     */
    @PostMapping("/identify")
    public IdentifyResult identify(@RequestBody IdentifyRequest body) {
        IdentifyResult r = household.identify(body.faces(), body.model());
        if (r.locked()) {
            // Nikogo znanego w tej klatce: bilet NIE jest kasowany (chwilowe odwrocenie glowy nie moze
            // wylogowac w trakcie polecenia) - po prostu przestaje sie odswiezac i wygasa po TTL.
            // Natychmiastowa blokada = DELETE /session (reczna, auto-blokada, obca osoba w kadrze).
            return r;
        }
        List<UUID> present = r.present().stream().map(m -> UUID.fromString(m.id())).toList();
        return r.withSession(sessions.open(present, UUID.fromString(r.primary().id()), body.session()).token());
    }

    @GetMapping("/session")
    public SessionInfo session(@RequestHeader(value = SESSION, required = false) String token) {
        HubSession s = requireSession(token);
        List<MemberDto> present = s.present().stream().map(household::getMember).toList();
        java.util.EnumSet<Permission> perms = java.util.EnumSet.noneOf(Permission.class);
        for (Permission p : Permission.values()) if (household.checkAll(s.present(), p).allowed()) perms.add(p);
        return new SessionInfo(household.getMember(s.primary()), present, perms, s.expiresAt().toString());
    }

    /** Czy osoby przed hubem moga teraz zrobic dana rzecz (czesc wspolna ich uprawnien). */
    @GetMapping("/session/check")
    public AccessDecision checkSession(@RequestHeader(value = SESSION, required = false) String token,
                                       @RequestParam Permission permission) {
        return household.checkAll(requireSession(token).present(), permission);
    }

    /** Przedluzenie biletu bez kamery (zalogowany PIN-em korzysta z ekranu) - ten sam sklad osob. */
    @PostMapping("/session/refresh")
    public Map<String, String> refreshSession(@RequestHeader(value = SESSION, required = false) String token) {
        HubSession s = requireSession(token);
        return Map.of("session", sessions.open(s.present(), s.primary(), token).token());
    }

    /** "Zablokuj" - bilet przestaje dzialac. */
    @DeleteMapping("/session")
    public ResponseEntity<Void> lock(@RequestHeader(value = SESSION, required = false) String token) {
        sessions.close(token);
        return ResponseEntity.noContent().build();
    }

    // ---- domownicy

    @GetMapping("/members")
    public List<MemberDto> members() {
        return household.listMembers();
    }

    @GetMapping("/members/{id}")
    public MemberDto member(@PathVariable UUID id) {
        return household.getMember(id);
    }

    @PostMapping("/members")
    public MemberDto addMember(@RequestHeader(value = SESSION, required = false) String token,
                               @RequestBody CreateMemberRequest body) {
        return household.addMember(manager(token), body.name(), body.role());
    }

    @PutMapping("/members/{id}/role")
    public MemberDto changeRole(@RequestHeader(value = SESSION, required = false) String token,
                                @PathVariable UUID id, @RequestBody RoleRequest body) {
        MemberDto m = household.changeRole(manager(token), id, body.role());
        sessions.closeAllWith(id); // nowa rola obowiazuje od razu
        return m;
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<Void> removeMember(@RequestHeader(value = SESSION, required = false) String token,
                                             @PathVariable UUID id) {
        household.removeMember(manager(token), id);
        sessions.closeAllWith(id);
        return ResponseEntity.noContent().build();
    }

    /** Swoja twarz dodaje osoba z biletem; cudza - tylko wlasciciel (przy samych doroslych przed hubem). */
    @PostMapping("/members/{id}/faces")
    public Map<String, Long> addFace(@RequestHeader(value = SESSION, required = false) String token,
                                     @PathVariable UUID id, @RequestBody FaceRequest body) {
        HubSession s = requireSession(token);
        UUID actor = s.primary().equals(id) ? s.primary() : manager(token);
        return Map.of("faces", household.addFace(actor, id, body.embedding(), body.model()));
    }

    // ---- uprawnienia

    @GetMapping("/members/{id}/access")
    public AccessReport access(@PathVariable UUID id) {
        return household.accessReport(id);
    }

    @GetMapping("/members/{id}/check")
    public AccessDecision check(@PathVariable UUID id, @RequestParam Permission permission) {
        return household.check(id, permission);
    }

    @PutMapping("/members/{id}/rules")
    public Map<String, String> setRule(@RequestHeader(value = SESSION, required = false) String token,
                                       @PathVariable UUID id, @RequestBody RuleRequest body) {
        return household.setRule(manager(token), id, body.key(), body.value());
    }

    /** Zgoda rodzica (docelowo z PIN-em - rodzic potwierdza na tablecie przy dziecku). */
    @PostMapping("/members/{id}/grants")
    public Map<String, String> grant(@RequestHeader(value = SESSION, required = false) String token,
                                     @PathVariable UUID id, @RequestBody GrantRequest body) {
        return Map.of("validUntil", household.grant(manager(token), id, body.permission(), body.minutes()));
    }

    // ---- preferencje

    @GetMapping("/members/{id}/preferences")
    public Map<String, String> preferences(@PathVariable UUID id) {
        return household.getPreferences(id);
    }

    @PutMapping("/members/{id}/preferences")
    public Map<String, String> setPreference(@RequestHeader(value = SESSION, required = false) String token,
                                             @PathVariable UUID id, @RequestBody PreferenceRequest body) {
        HubSession s = requireSession(token);
        UUID actor = s.primary().equals(id) ? s.primary() : manager(token);
        return household.setPreference(actor, id, body.key(), body.value());
    }

    // ---- PIN rodzica

    /** Domownik ustawia swoj PIN (pusty = usun) - tylko sam za siebie. */
    @PutMapping("/members/{id}/pin")
    public Map<String, Object> setPin(@RequestHeader(value = SESSION, required = false) String token,
                                      @PathVariable UUID id, @RequestBody PinRequest body) {
        UUID actor = requireSession(token).primary();
        return Map.of("hasPin", household.setPin(actor, id, body.pin()));
    }

    /** Ekran blokady: logowanie PIN-em zamiast twarzy. Bilet jak z Face ID (ta jedna osoba). */
    @PostMapping("/pin-login")
    public IdentifyResult pinLogin(@RequestBody PinRequest body) {
        IdentifyResult r = household.loginWithPin(body.pin());
        UUID id = UUID.fromString(r.primary().id());
        return r.withSession(sessions.open(List.of(id), id, null).token());
    }

    /** Dziecko przy hubie prosi o zgode, rodzic wpisuje PIN: zgoda dla osob przed hubem (z biletu). */
    @PostMapping("/pin-approval")
    public HouseholdDtos.PinApproval approveWithPin(@RequestHeader(value = SESSION, required = false) String token,
                                                    @RequestBody PinApprovalRequest body) {
        return household.approveWithPin(requireSession(token).present(), body.pin(), body.permission(), body.minutes());
    }

    // ---- Tryb Goscia

    @GetMapping("/guest-mode")
    public GuestModeDto guestMode() {
        return household.guestMode();
    }

    @PostMapping("/guest-mode")
    public GuestModeDto setGuestMode(@RequestHeader(value = SESSION, required = false) String token,
                                     @RequestBody GuestModeRequest body) {
        return household.setGuestMode(manager(token), body.minutes());
    }

    // ---- pomocnicze

    private HubSession requireSession(String token) {
        return sessions.get(token).orElseThrow(() -> HouseholdException.unauthorized("Sesja wygasła – spójrz w kamerę."));
    }

    /**
     * Akcje zarzadcze: w imieniu osoby z biletu, ale tylko gdy przed hubem nie ma dziecka ani goscia
     * (dziecko stojace obok rodzica nie "pozyczy" jego uprawnien).
     */
    private UUID manager(String token) {
        HubSession s = requireSession(token);
        for (UUID id : s.present()) {
            String role = household.getMember(id).role();
            if (role.equals(Role.CHILD.name()) || role.equals(Role.GUEST.name())) {
                throw HouseholdException.forbidden("Zmiany ustawień tylko wtedy, gdy przy hubie są sami dorośli.");
            }
        }
        return s.primary();
    }

    @ExceptionHandler(HouseholdException.class)
    public ResponseEntity<Map<String, String>> onError(HouseholdException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
    }
}
