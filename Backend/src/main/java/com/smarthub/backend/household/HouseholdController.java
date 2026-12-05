package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdDtos.AccessReport;
import com.smarthub.backend.household.HouseholdDtos.GuestModeDto;
import com.smarthub.backend.household.HouseholdDtos.IdentifyResult;
import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import lombok.RequiredArgsConstructor;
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
 * <p>TYMCZASOWO: kto wykonuje akcje, podaje naglowek {@code X-Member-Id}. Nastepny krok: bilet sesji
 * wydawany przez {@code /identify} po rozpoznaniu twarzy, zeby przegladarka nie mogla podac cudzego id.
 */
@RestController
@RequestMapping("/api/v1/household")
@RequiredArgsConstructor
public class HouseholdController {

    static final String ACTOR = "X-Member-Id";

    private final HouseholdService household;

    public record CreateMemberRequest(String name, Role role) {
    }

    public record RoleRequest(Role role) {
    }

    public record FaceRequest(float[] embedding, String model) {
    }

    public record IdentifyRequest(List<float[]> faces, String model) {
    }

    public record RuleRequest(String key, String value) {
    }

    public record PreferenceRequest(String key, String value) {
    }

    public record GrantRequest(Permission permission, int minutes) {
    }

    public record GuestModeRequest(int minutes) {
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

    /** Pierwsza osoba w pustym domu zostaje wlascicielem (bez naglowka); pozniej dodaje tylko wlasciciel. */
    @PostMapping("/members")
    public MemberDto addMember(@RequestHeader(value = ACTOR, required = false) UUID actor,
                               @RequestBody CreateMemberRequest body) {
        return household.addMember(actor, body.name(), body.role());
    }

    @PutMapping("/members/{id}/role")
    public MemberDto changeRole(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                @PathVariable UUID id, @RequestBody RoleRequest body) {
        return household.changeRole(actor, id, body.role());
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<Void> removeMember(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                             @PathVariable UUID id) {
        household.removeMember(actor, id);
        return ResponseEntity.noContent().build();
    }

    // ---- Face ID

    @PostMapping("/members/{id}/faces")
    public Map<String, Long> addFace(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                     @PathVariable UUID id, @RequestBody FaceRequest body) {
        return Map.of("faces", household.addFace(actor, id, body.embedding(), body.model()));
    }

    /** Odciski wszystkich twarzy z kadru (od najwiekszej) -> kto jest przed hubem i co wolno. */
    @PostMapping("/identify")
    public IdentifyResult identify(@RequestBody IdentifyRequest body) {
        return household.identify(body.faces(), body.model());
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
    public Map<String, String> setRule(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                       @PathVariable UUID id, @RequestBody RuleRequest body) {
        return household.setRule(actor, id, body.key(), body.value());
    }

    @PostMapping("/members/{id}/grants")
    public Map<String, String> grant(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                     @PathVariable UUID id, @RequestBody GrantRequest body) {
        return Map.of("validUntil", household.grant(actor, id, body.permission(), body.minutes()));
    }

    // ---- preferencje

    @GetMapping("/members/{id}/preferences")
    public Map<String, String> preferences(@PathVariable UUID id) {
        return household.getPreferences(id);
    }

    @PutMapping("/members/{id}/preferences")
    public Map<String, String> setPreference(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                             @PathVariable UUID id, @RequestBody PreferenceRequest body) {
        return household.setPreference(actor, id, body.key(), body.value());
    }

    // ---- Tryb Goscia

    @GetMapping("/guest-mode")
    public GuestModeDto guestMode() {
        return household.guestMode();
    }

    @PostMapping("/guest-mode")
    public GuestModeDto setGuestMode(@RequestHeader(value = ACTOR, required = false) UUID actor,
                                     @RequestBody GuestModeRequest body) {
        return household.setGuestMode(actor, body.minutes());
    }

    @ExceptionHandler(HouseholdException.class)
    public ResponseEntity<Map<String, String>> onError(HouseholdException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
    }
}
