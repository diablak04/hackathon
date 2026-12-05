package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdDtos.AccessReport;
import com.smarthub.backend.household.HouseholdDtos.GuestModeDto;
import com.smarthub.backend.household.HouseholdDtos.IdentifyResult;
import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import com.smarthub.backend.household.HouseholdDtos.PinApproval;
import com.smarthub.backend.household.HouseholdDtos.RecognizedFace;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Domownicy, Face ID i uprawnienia.
 *
 * <p>Zasady bezpieczenstwa (m.in. zeby dziecko nie moglo "przelogowac sie" na goscia):
 * <ol>
 *   <li>Kim jestes, decyduje twarz - nie ma wyboru konta z listy.</li>
 *   <li>Brak twarzy = blokada, a nie gosc. Gosc = zywa, NIEZNANA twarz i wlaczony Tryb Goscia.</li>
 *   <li>Kilka osob w kadrze = obowiazuje czesc wspolna ich uprawnien (dziecko + gosc = prawa dziecka i goscia naraz).</li>
 *   <li>Uprawnienia sprawdza serwer ({@link #check}), nie przegladarka.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class HouseholdService {

    public static final UUID GUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final String GUEST_MODE_UNTIL = "guest_mode_until";
    static final String PIN_FAILURES = "pin_failures";
    static final String PIN_LOCKED_UNTIL = "pin_locked_until";
    /** Tyle zlych PIN-ow z rzedu -> blokada wpisywania na PIN_LOCK_MINUTES (dziecko nie zgadnie 4 cyfr). */
    static final int PIN_MAX_FAILURES = 5;
    static final int PIN_LOCK_MINUTES = 5;
    private static final Pattern PIN = Pattern.compile("\\d{4,8}");
    private final PasswordEncoder pinEncoder = new BCryptPasswordEncoder();
    static final int MAX_FACES_PER_MEMBER = 20;
    static final int MAX_GUEST_MODE_MINUTES = 24 * 60;
    static final int MAX_GRANT_MINUTES = 12 * 60;

    private static final Pattern RULE_KEY = Pattern.compile("^(hours|deny):([A-Z_]+)$");
    private static final Pattern PREF_KEY = Pattern.compile("^[a-z0-9_.]{1,60}$");
    private static final Pattern WINDOW = Pattern.compile("^\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2}$");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("H:mm");

    public record MembersUpdatedEvent(List<MemberDto> members) {
    }

    private final MemberRepository members;
    private final FaceEmbeddingRepository faces;
    private final MemberRuleRepository rules;
    private final MemberPreferenceRepository preferences;
    private final PermissionGrantRepository grants;
    private final HouseholdSettingRepository settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** Minimalne podobienstwo twarzy (skala jak human.match.similarity). */
    @Value("${hub.household.face-match-threshold:0.62}")
    private double matchThreshold = 0.62;

    // ------------------------------------------------------------------ domownicy

    public List<MemberDto> listMembers() {
        return members.findAllByActiveTrueOrderByCreatedAtAsc().stream()
                .map(m -> MemberDto.from(m, faces.countByMemberId(m.getId())))
                .toList();
    }

    /** Domownik po imieniu (bez wielkosci liter; bez konta goscia). Do przypisywania zadan "dla Zosi". */
    public java.util.Optional<UUID> findMemberIdByName(String name) {
        if (name == null || name.isBlank()) return java.util.Optional.empty();
        String n = name.trim();
        return members.findAllByActiveTrueOrderByCreatedAtAsc().stream()
                .filter(m -> !m.isSystemAccount() && m.getName().equalsIgnoreCase(n))
                .map(HouseholdMember::getId)
                .findFirst();
    }

    /** Czy dom ma juz kogos poza kontem goscia (jesli nie - pierwsze uruchomienie). */
    public boolean hasMembers() {
        return members.countBySystemAccountFalse() > 0;
    }

    public MemberDto getMember(UUID id) {
        HouseholdMember m = member(id);
        return MemberDto.from(m, faces.countByMemberId(id));
    }

    /**
     * Dodaje domownika. Pierwsza osoba w pustym domu zostaje wlascicielem (bez aktora).
     * Pozniej dodawac moze tylko wlasciciel; mozna dodac ADMIN, USER albo CHILD.
     */
    @Transactional
    public MemberDto addMember(UUID actorId, String name, Role role) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 60) throw HouseholdException.badRequest("Podaj imię (1–60 znaków).");

        Role finalRole;
        if (members.countBySystemAccountFalse() == 0) {
            finalRole = Role.OWNER; // pierwsze uruchomienie
        } else {
            require(actorId, Permission.MANAGE_MEMBERS);
            if (role == null) throw HouseholdException.badRequest("Podaj rolę: ADMIN, USER albo CHILD.");
            if (role == Role.OWNER) throw HouseholdException.badRequest("Dom ma już właściciela.");
            if (role == Role.GUEST) throw HouseholdException.badRequest("Konto gościa jest jedno i wspólne.");
            finalRole = role;
        }
        OffsetDateTime now = now();
        HouseholdMember m = new HouseholdMember();
        m.setId(UUID.randomUUID());
        m.setName(n);
        m.setRole(finalRole);
        m.setActive(true);
        m.setSystemAccount(false);
        m.setCreatedAt(now);
        m.setUpdatedAt(now);
        members.save(m);
        broadcast();
        return MemberDto.from(m, 0);
    }

    @Transactional
    public MemberDto changeRole(UUID actorId, UUID memberId, Role role) {
        require(actorId, Permission.MANAGE_MEMBERS);
        HouseholdMember m = editable(memberId);
        if (m.getRole() == Role.OWNER) throw HouseholdException.badRequest("Nie można zmienić roli właściciela.");
        if (role == null || role == Role.OWNER || role == Role.GUEST) {
            throw HouseholdException.badRequest("Dozwolone role: ADMIN, USER, CHILD.");
        }
        m.setRole(role);
        m.setUpdatedAt(now());
        members.save(m);
        broadcast();
        return MemberDto.from(m, faces.countByMemberId(memberId));
    }

    /** Usuwa osobe razem z jej odciskami twarzy, zasadami i preferencjami (ON DELETE CASCADE). */
    @Transactional
    public void removeMember(UUID actorId, UUID memberId) {
        require(actorId, Permission.MANAGE_MEMBERS);
        HouseholdMember m = editable(memberId);
        if (m.getRole() == Role.OWNER) throw HouseholdException.badRequest("Nie można usunąć właściciela.");
        members.delete(m);
        members.flush();
        broadcast();
    }

    // ------------------------------------------------------------------ twarze

    /** Dodaje odcisk twarzy: sobie samemu albo (wlasciciel) komukolwiek. Najstarsze ujecia ponad limit sa usuwane. */
    @Transactional
    public long addFace(UUID actorId, UUID memberId, float[] vector, String model) {
        HouseholdMember target = editable(memberId);
        HouseholdMember actor = actor(actorId);
        if (!actor.getId().equals(target.getId()) && !actor.getRole().has(Permission.MANAGE_MEMBERS)) {
            throw HouseholdException.forbidden("Twarz może dodać tylko ta osoba albo właściciel.");
        }
        if (vector == null || vector.length < 64 || vector.length > 4096) {
            throw HouseholdException.badRequest("Nieprawidłowy odcisk twarzy.");
        }
        List<FaceEmbedding> existing = faces.findByMemberIdOrderByCreatedAtAsc(memberId);
        for (int i = 0; i <= existing.size() - MAX_FACES_PER_MEMBER; i++) faces.delete(existing.get(i));

        FaceEmbedding f = new FaceEmbedding();
        f.setId(UUID.randomUUID());
        f.setMemberId(memberId);
        f.setVector(vector);
        f.setModel(model == null || model.isBlank() ? FaceEmbedding.DEFAULT_MODEL : model.trim());
        f.setCreatedAt(now());
        faces.save(f);
        broadcast();
        return faces.countByMemberId(memberId);
    }

    /**
     * Rozpoznaje WSZYSTKIE twarze z kadru i ustala, czyje prawa obowiazuja.
     * Brak twarzy albo tylko nieznane twarze przy wylaczonym Trybie Goscia = blokada.
     */
    @Transactional(readOnly = true)
    public IdentifyResult identify(List<float[]> descriptors, String model) {
        String m = model == null || model.isBlank() ? FaceEmbedding.DEFAULT_MODEL : model.trim();
        List<FaceEmbedding> known = faces.findAllForMatching(m);
        boolean guestOn = guestModeActive();

        Map<UUID, HouseholdMember> present = new LinkedHashMap<>();
        List<RecognizedFace> recognized = new ArrayList<>();
        int unknown = 0;
        List<float[]> input = descriptors == null ? List.of() : descriptors;
        for (int i = 0; i < input.size(); i++) {
            float[] d = input.get(i);
            FaceEmbedding best = null;
            double bestSim = 0;
            for (FaceEmbedding f : known) {
                double s = FaceMatcher.similarity(d, f.vector());
                if (s > bestSim) {
                    bestSim = s;
                    best = f;
                }
            }
            if (best != null && bestSim >= matchThreshold) {
                HouseholdMember hm = members.findById(best.getMemberId()).orElse(null);
                if (hm != null && hm.isActive()) {
                    present.putIfAbsent(hm.getId(), hm);
                    recognized.add(new RecognizedFace(i, hm.getId().toString(), hm.getName(), hm.getRole().name(), bestSim));
                    continue;
                }
            }
            unknown++;
            recognized.add(new RecognizedFace(i, null, null, null, bestSim));
        }

        // Nieznane twarze licza sie jako gosc TYLKO przy wlaczonym Trybie Goscia. Wtedy gosc obniza prawa wszystkich.
        if (unknown > 0 && guestOn) members.findById(GUEST_ID).ifPresent(g -> present.putIfAbsent(g.getId(), g));

        if (present.isEmpty()) {
            String reason = input.isEmpty() ? "Nie widzę twarzy."
                    : "Nie rozpoznaję tej twarzy" + (guestOn ? "." : ", a Tryb Gościa jest wyłączony.");
            return new IdentifyResult(true, reason, null, List.of(), recognized, unknown, guestOn, Set.of(), null);
        }

        Set<Permission> effective = EnumSet.noneOf(Permission.class);
        for (Permission p : Permission.values()) {
            if (checkAll(present.keySet(), p).allowed()) effective.add(p);
        }
        // primary = pierwsza znana twarz (przegladarka wysyla twarze od najwiekszej / najblizszej)
        List<MemberDto> presentDtos = present.values().stream()
                .map(x -> MemberDto.from(x, faces.countByMemberId(x.getId()))).toList();
        return new IdentifyResult(false, null, presentDtos.get(0), presentDtos, recognized, unknown, guestOn, effective, null);
    }

    // ------------------------------------------------------------------ uprawnienia

    /** Czy dana osoba moze teraz zrobic dana rzecz (rola + zasady + zgody + Tryb Goscia). */
    @Transactional(readOnly = true)
    public AccessDecision check(UUID memberId, Permission p) {
        Optional<HouseholdMember> found = members.findById(memberId);
        if (found.isEmpty()) return AccessDecision.deny("Nieznana osoba.");
        return check(found.get(), p);
    }

    /** Kilka osob przed hubem: wolno tylko to, na co pozwala kazdej z nich. */
    @Transactional(readOnly = true)
    public AccessDecision checkAll(Collection<UUID> memberIds, Permission p) {
        if (memberIds == null || memberIds.isEmpty()) return AccessDecision.deny("Hub jest zablokowany.");
        AccessDecision last = null;
        for (UUID id : memberIds) {
            last = check(id, p);
            if (!last.allowed()) return last;
        }
        return last;
    }

    private AccessDecision check(HouseholdMember m, Permission p) {
        if (!m.isActive()) return AccessDecision.deny("Konto " + m.getName() + " jest nieaktywne.");
        if (m.getRole() == Role.GUEST && !guestModeActive()) return AccessDecision.deny("Tryb Gościa jest wyłączony.");

        OffsetDateTime now = now();
        Optional<PermissionGrant> grant = p.isGrantable()
                ? grants.findFirstByMemberIdAndPermissionAndValidUntilAfterOrderByValidUntilDesc(m.getId(), p, now)
                : Optional.empty();
        if (grant.isPresent()) {
            return AccessDecision.allow("Zgoda rodzica do " + grant.get().getValidUntil().toLocalTime().format(HM) + ".");
        }
        if (!m.getRole().has(p)) {
            return AccessDecision.deny(cap(p.getLabel()) + ": niedostępne dla roli " + m.getRole().getLabel() + ".");
        }
        if (p.isGrantable()) {
            Optional<MemberRule> deny = rules.findByMemberIdAndKey(m.getId(), "deny:" + p.name());
            if (deny.isPresent() && Boolean.parseBoolean(deny.get().getValue())) {
                return AccessDecision.deny(cap(p.getLabel()) + ": zablokowane przez rodzica.");
            }
            Optional<MemberRule> hours = rules.findByMemberIdAndKey(m.getId(), "hours:" + p.name());
            if (hours.isPresent() && !withinWindows(hours.get().getValue(), now.toLocalTime())) {
                return AccessDecision.deny(cap(p.getLabel()) + " tylko w godzinach " + hours.get().getValue().replace("-", "–")
                        + ". Poproś rodzica o zgodę.");
            }
        }
        return AccessDecision.allow("OK");
    }

    /** Pelny raport uprawnien osoby (do panelu rodzica i debugowania). */
    @Transactional(readOnly = true)
    public AccessReport accessReport(UUID memberId) {
        HouseholdMember m = member(memberId);
        Map<Permission, AccessDecision> access = new EnumMap<>(Permission.class);
        for (Permission p : Permission.values()) access.put(p, check(m, p));
        Map<String, String> r = new LinkedHashMap<>();
        rules.findByMemberIdOrderByKeyAsc(memberId).forEach(x -> r.put(x.getKey(), x.getValue()));
        List<String> g = grants.findByMemberIdAndValidUntilAfterOrderByValidUntilAsc(memberId, now()).stream()
                .map(x -> x.getPermission().name() + " do " + x.getValidUntil().toLocalTime().format(HM)).toList();
        return new AccessReport(MemberDto.from(m, faces.countByMemberId(memberId)), access, r, g);
    }

    // ------------------------------------------------------------------ zasady (owner/admin)

    /**
     * Ustawia albo (pusta wartosc) usuwa zasade. Wlasciciel moze ograniczac kazdego poza soba,
     * admin tylko dzieci i goscia.
     */
    @Transactional
    public Map<String, String> setRule(UUID actorId, UUID memberId, String key, String value) {
        HouseholdMember actor = require(actorId, Permission.MANAGE_RULES);
        HouseholdMember target = member(memberId);
        if (target.getRole() == Role.OWNER) throw HouseholdException.forbidden("Właściciela nie można ograniczać.");
        if (actor.getRole() != Role.OWNER && target.getRole() != Role.CHILD && target.getRole() != Role.GUEST) {
            throw HouseholdException.forbidden("Admin może ustawiać limity tylko dzieciom i gościom.");
        }
        String k = key == null ? "" : key.trim();
        var km = RULE_KEY.matcher(k);
        if (!km.matches()) throw HouseholdException.badRequest("Klucz zasady: hours:<UPRAWNIENIE> albo deny:<UPRAWNIENIE>.");
        Permission p = permission(km.group(2));
        if (!p.isGrantable()) throw HouseholdException.badRequest("Tego uprawnienia nie można ograniczać zasadą.");

        Optional<MemberRule> existing = rules.findByMemberIdAndKey(memberId, k);
        if (value == null || value.isBlank()) {
            existing.ifPresent(rules::delete);
        } else {
            String v = value.trim().replace("–", "-").replace(" ", "");
            if (km.group(1).equals("hours")) validateWindows(v);
            else if (!v.equals("true") && !v.equals("false")) throw HouseholdException.badRequest("deny: wartość true albo false.");
            MemberRule rule = existing.orElseGet(() -> {
                MemberRule nr = new MemberRule();
                nr.setId(UUID.randomUUID());
                nr.setMemberId(memberId);
                nr.setKey(k);
                return nr;
            });
            rule.setValue(v);
            rule.setUpdatedBy(actor.getId());
            rule.setUpdatedAt(now());
            rules.save(rule);
        }
        rules.flush();
        Map<String, String> out = new LinkedHashMap<>();
        rules.findByMemberIdOrderByKeyAsc(memberId).forEach(x -> out.put(x.getKey(), x.getValue()));
        return out;
    }

    /** Jednorazowa zgoda rodzica (docelowo po podaniu PIN-u). */
    @Transactional
    public String grant(UUID actorId, UUID memberId, Permission permission, int minutes) {
        HouseholdMember actor = require(actorId, Permission.GRANT_OVERRIDE);
        HouseholdMember target = member(memberId);
        if (permission == null || !permission.isGrantable()) throw HouseholdException.badRequest("Na to nie można dać zgody.");
        if (minutes < 1 || minutes > MAX_GRANT_MINUTES) throw HouseholdException.badRequest("Zgoda na 1–720 minut.");
        if (target.getRole() == Role.OWNER) throw HouseholdException.badRequest("Właściciel nie potrzebuje zgód.");
        PermissionGrant g = new PermissionGrant();
        g.setId(UUID.randomUUID());
        g.setMemberId(memberId);
        g.setPermission(permission);
        g.setGrantedBy(actor.getId());
        g.setCreatedAt(now());
        g.setValidUntil(now().plusMinutes(minutes));
        grants.save(g);
        return g.getValidUntil().toString();
    }

    // ------------------------------------------------------------------ PIN rodzica

    /**
     * Ustawia (albo usuwa - pusty pin) wlasny PIN: logowanie na ekranie blokady (kazdy domownik), a u rodzicow
     * (GRANT_OVERRIDE) takze zgody dla dzieci. PIN: 4-8 cyfr, unikalny w domu, w bazie tylko hash BCrypt.
     */
    @Transactional
    public boolean setPin(UUID actorId, UUID memberId, String pin) {
        HouseholdMember actor = editable(actorId);
        if (!actor.getId().equals(memberId)) throw HouseholdException.forbidden("PIN ustawia tylko sama osoba.");
        if (pin == null || pin.isBlank()) {
            actor.setPinHash(null);
        } else {
            String p = pin.trim();
            if (!PIN.matcher(p).matches()) throw HouseholdException.badRequest("PIN: od 4 do 8 cyfr.");
            boolean taken = members.findAllByActiveTrueOrderByCreatedAtAsc().stream()
                    .anyMatch(m -> !m.getId().equals(actor.getId()) && m.getPinHash() != null && pinEncoder.matches(p, m.getPinHash()));
            if (taken) throw HouseholdException.badRequest("Ten PIN jest już zajęty – wybierz inny.");
            actor.setPinHash(pinEncoder.encode(p));
        }
        actor.setUpdatedAt(now());
        members.save(actor);
        broadcast();
        return actor.getPinHash() != null;
    }

    /**
     * Rodzic wpisuje PIN na hubie, przy ktorym stoi dziecko: zgoda na {@code permission} na {@code minutes}
     * dla kazdej osoby przed hubem, ktorej tego brakuje. Zly PIN liczy sie do blokady (5 prob -> 5 minut).
     */
    @Transactional(noRollbackFor = HouseholdException.class)
    public PinApproval approveWithPin(Collection<UUID> present, String pin, Permission permission, int minutes) {
        if (permission == null || !permission.isGrantable()) throw HouseholdException.badRequest("Na to nie można dać zgody.");
        Optional<OffsetDateTime> lockedUntil = setting(PIN_LOCKED_UNTIL).map(OffsetDateTime::parse);
        if (lockedUntil.isPresent() && lockedUntil.get().isAfter(now())) {
            throw HouseholdException.forbidden("Za dużo błędnych PIN-ów. Spróbuj ponownie za kilka minut.");
        }
        Optional<HouseholdMember> parent = Optional.of(matchPin(pin))
                .filter(m -> m.getRole().has(Permission.GRANT_OVERRIDE));
        if (parent.isEmpty()) throw HouseholdException.forbidden("To nie jest PIN rodzica.");

        List<String> grantedTo = new ArrayList<>();
        String until = null;
        for (UUID id : present) {
            HouseholdMember m = member(id);
            if (m.getRole() == Role.OWNER || check(id, permission).allowed()) continue;
            until = grant(parent.get().getId(), id, permission, minutes);
            grantedTo.add(m.getName());
        }
        return new PinApproval(parent.get().getName(), permission.name(), until, grantedTo);
    }

    /**
     * Logowanie PIN-em na ekranie blokady (zamiast twarzy). Wynik jak z Face ID: ta osoba przed hubem
     * i jej uprawnienia - bilet dokleja kontroler.
     */
    @Transactional(noRollbackFor = HouseholdException.class)
    public IdentifyResult loginWithPin(String pin) {
        HouseholdMember m = matchPin(pin);
        Set<Permission> effective = EnumSet.noneOf(Permission.class);
        for (Permission p : Permission.values()) {
            if (check(m, p).allowed()) effective.add(p);
        }
        MemberDto dto = MemberDto.from(m, faces.countByMemberId(m.getId()));
        return new IdentifyResult(false, null, dto, List.of(dto), List.of(), 0, guestModeActive(), effective, null);
    }

    /** Czyj to PIN. Zly PIN liczy sie do blokady (5 prob -> 5 minut) - wspolne dla logowania i zgod. */
    private HouseholdMember matchPin(String pin) {
        Optional<OffsetDateTime> lockedUntil = setting(PIN_LOCKED_UNTIL).map(OffsetDateTime::parse);
        if (lockedUntil.isPresent() && lockedUntil.get().isAfter(now())) {
            throw HouseholdException.forbidden("Za dużo błędnych PIN-ów. Spróbuj ponownie za kilka minut.");
        }
        String p = pin == null ? "" : pin.trim();
        Optional<HouseholdMember> owner = PIN.matcher(p).matches()
                ? members.findAllByActiveTrueOrderByCreatedAtAsc().stream()
                    .filter(m -> m.getPinHash() != null && !m.isSystemAccount())
                    .filter(m -> pinEncoder.matches(p, m.getPinHash()))
                    .findFirst()
                : Optional.empty();
        if (owner.isEmpty()) {
            int fails = setting(PIN_FAILURES).map(Integer::parseInt).orElse(0) + 1;
            if (fails >= PIN_MAX_FAILURES) {
                putSetting(PIN_LOCKED_UNTIL, now().plusMinutes(PIN_LOCK_MINUTES).toString());
                putSetting(PIN_FAILURES, null);
                throw HouseholdException.forbidden("Za dużo błędnych PIN-ów. Wpisywanie zablokowane na " + PIN_LOCK_MINUTES + " minut.");
            }
            putSetting(PIN_FAILURES, String.valueOf(fails));
            throw HouseholdException.forbidden("Zły PIN.");
        }
        putSetting(PIN_FAILURES, null);
        putSetting(PIN_LOCKED_UNTIL, null);
        return owner.get();
    }

    private Optional<String> setting(String key) {
        return settings.findById(key).map(HouseholdSetting::getValue);
    }

    /** value == null = usun. */
    private void putSetting(String key, String value) {
        if (value == null) {
            settings.findById(key).ifPresent(settings::delete);
        } else {
            HouseholdSetting s = settings.findById(key).orElseGet(() -> {
                HouseholdSetting ns = new HouseholdSetting();
                ns.setKey(key);
                return ns;
            });
            s.setValue(value);
            s.setUpdatedAt(now());
            settings.save(s);
        }
        settings.flush();
    }

    // ------------------------------------------------------------------ preferencje (osoba sama)

    public Map<String, String> getPreferences(UUID memberId) {
        member(memberId);
        Map<String, String> out = new LinkedHashMap<>();
        preferences.findByMemberIdOrderByKeyAsc(memberId).forEach(p -> out.put(p.getKey(), p.getValue()));
        return out;
    }

    @Transactional
    public Map<String, String> setPreference(UUID actorId, UUID memberId, String key, String value) {
        HouseholdMember actor = actor(actorId);
        HouseholdMember target = member(memberId);
        if (!actor.getId().equals(target.getId()) && actor.getRole() != Role.OWNER) {
            throw HouseholdException.forbidden("Preferencje zmienia sama osoba albo właściciel.");
        }
        String k = key == null ? "" : key.trim().toLowerCase();
        if (!PREF_KEY.matcher(k).matches()) throw HouseholdException.badRequest("Klucz: małe litery, cyfry, _ i . (do 60).");
        Optional<MemberPreference> existing = preferences.findByMemberIdAndKey(memberId, k);
        if (value == null || value.isBlank()) {
            existing.ifPresent(preferences::delete);
        } else {
            if (value.length() > 255) throw HouseholdException.badRequest("Wartość do 255 znaków.");
            MemberPreference p = existing.orElseGet(() -> {
                MemberPreference np = new MemberPreference();
                np.setId(UUID.randomUUID());
                np.setMemberId(memberId);
                np.setKey(k);
                return np;
            });
            p.setValue(value.trim());
            p.setUpdatedAt(now());
            preferences.save(p);
        }
        preferences.flush();
        return getPreferences(memberId);
    }

    // ------------------------------------------------------------------ Tryb Goscia

    public GuestModeDto guestMode() {
        Optional<OffsetDateTime> until = guestModeUntil();
        boolean active = until.isPresent() && until.get().isAfter(now());
        return new GuestModeDto(active, active ? until.get().toString() : null);
    }

    /** Wlacza Tryb Goscia na podana liczbe minut (0 = wylacz). Dziecko nie moze. */
    @Transactional
    public GuestModeDto setGuestMode(UUID actorId, int minutes) {
        require(actorId, Permission.TOGGLE_GUEST_MODE);
        if (minutes < 0 || minutes > MAX_GUEST_MODE_MINUTES) throw HouseholdException.badRequest("Tryb Gościa na 0–1440 minut.");
        if (minutes == 0) {
            settings.findById(GUEST_MODE_UNTIL).ifPresent(settings::delete);
        } else {
            HouseholdSetting s = settings.findById(GUEST_MODE_UNTIL).orElseGet(() -> {
                HouseholdSetting ns = new HouseholdSetting();
                ns.setKey(GUEST_MODE_UNTIL);
                return ns;
            });
            s.setValue(now().plusMinutes(minutes).toString());
            s.setUpdatedAt(now());
            settings.save(s);
        }
        settings.flush();
        return guestMode();
    }

    boolean guestModeActive() {
        return guestModeUntil().map(u -> u.isAfter(now())).orElse(false);
    }

    private Optional<OffsetDateTime> guestModeUntil() {
        return settings.findById(GUEST_MODE_UNTIL).flatMap(s -> {
            try {
                return Optional.of(OffsetDateTime.parse(s.getValue()));
            } catch (DateTimeParseException e) {
                return Optional.empty();
            }
        });
    }

    // ------------------------------------------------------------------ pomocnicze

    private HouseholdMember actor(UUID actorId) {
        if (actorId == null) throw HouseholdException.unauthorized("Nie wiem, kto wykonuje tę akcję.");
        HouseholdMember a = members.findById(actorId).orElseThrow(() -> HouseholdException.unauthorized("Nieznana osoba."));
        if (!a.isActive()) throw HouseholdException.forbidden("Konto jest nieaktywne.");
        return a;
    }

    /** Uprawnienia zarzadcze wynikaja tylko z roli (nie da sie ich "pozyczyc" zgoda). */
    private HouseholdMember require(UUID actorId, Permission p) {
        HouseholdMember a = actor(actorId);
        if (a.getRole() == Role.GUEST || !a.getRole().has(p)) {
            throw HouseholdException.forbidden(cap(p.getLabel()) + ": niedostępne dla roli " + a.getRole().getLabel() + ".");
        }
        return a;
    }

    private HouseholdMember member(UUID id) {
        if (id == null) throw HouseholdException.badRequest("Brak id osoby.");
        return members.findById(id).orElseThrow(() -> HouseholdException.notFound("Nie ma takiej osoby."));
    }

    private HouseholdMember editable(UUID id) {
        HouseholdMember m = member(id);
        if (m.isSystemAccount()) throw HouseholdException.badRequest("Konta gościa nie można zmieniać.");
        return m;
    }

    private static Permission permission(String name) {
        try {
            return Permission.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw HouseholdException.badRequest("Nieznane uprawnienie: " + name);
        }
    }

    static void validateWindows(String value) {
        for (String w : value.split(",")) {
            if (!WINDOW.matcher(w).matches()) throw HouseholdException.badRequest("Godziny w formacie 16:00-19:00 (kilka po przecinku).");
            String[] p = w.split("-");
            try {
                LocalTime.parse(p[0], HM);
                LocalTime.parse(p[1], HM);
            } catch (DateTimeParseException e) {
                throw HouseholdException.badRequest("Nieprawidłowa godzina: " + w);
            }
        }
    }

    /** "16:00-19:00,07:00-08:00"; okno moze przechodzic przez polnoc (22:00-06:00). Koniec wylacznie. */
    static boolean withinWindows(String value, LocalTime t) {
        for (String w : value.split(",")) {
            String[] p = w.trim().split("-");
            if (p.length != 2) continue;
            LocalTime from = LocalTime.parse(p[0].trim(), HM);
            LocalTime to = LocalTime.parse(p[1].trim(), HM);
            boolean in = from.isBefore(to) ? !t.isBefore(from) && t.isBefore(to) : !t.isBefore(from) || t.isBefore(to);
            if (in) return true;
        }
        return false;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void broadcast() {
        events.publishEvent(new MembersUpdatedEvent(listMembers()));
    }
}
