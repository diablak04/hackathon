package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.IdentifyResult;
import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prawdziwa migracja Flyway (V1..V3) na H2 w trybie PostgreSQL + walidacja encji z tabelami,
 * oraz scenariusze bezpieczenstwa rol (m.in. dziecko nie obejdzie limitow przez konto goscia).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:household;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
class HouseholdServiceTests {

    /** Zegar testowy, ktory mozna przestawiac (godziny telewizji, wygasanie Trybu Goscia). */
    static class MutableClock extends Clock {
        Instant now = Instant.now();
        final ZoneId zone = ZoneId.of("Europe/Warsaw");

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return now; }

        void at(int hour, int minute) {
            now = ZonedDateTime.now(zone).withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant();
        }

        void plusMinutes(long m) { now = now.plusSeconds(m * 60); }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @Autowired HouseholdService household;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    final Random rnd = new Random(42);

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM household_settings");
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
        clock.at(12, 0);
    }

    float[] face() {
        float[] v = new float[1024];
        for (int i = 0; i < v.length; i++) v[i] = (float) (rnd.nextGaussian() * 0.3);
        return v;
    }

    /** Ta sama osoba, inne ujecie: drobny szum. */
    float[] sameFace(float[] base) {
        float[] v = base.clone();
        for (int i = 0; i < v.length; i++) v[i] += (float) (rnd.nextGaussian() * 0.01);
        return v;
    }

    UUID id(MemberDto m) {
        return UUID.fromString(m.id());
    }

    record Family(UUID owner, UUID admin, UUID user, UUID child, float[] ownerFace, float[] childFace, float[] userFace) {
    }

    Family family() {
        MemberDto owner = household.addMember(null, "Wiktor", null);
        UUID o = id(owner);
        UUID a = id(household.addMember(o, "Ania", Role.ADMIN));
        UUID u = id(household.addMember(o, "Tomek", Role.USER));
        UUID c = id(household.addMember(o, "Kasia", Role.CHILD));
        float[] of = face(), cf = face(), uf = face();
        household.addFace(o, o, of, null);
        household.addFace(c, c, cf, null);
        household.addFace(u, u, uf, null);
        return new Family(o, a, u, c, of, cf, uf);
    }

    // ------------------------------------------------------------------ baza i role

    @Test
    void migrationCreatesSingleGuestAccount() {
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM household_members WHERE role = 'GUEST'", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'hub_tasks' AND column_name = 'owner_id'",
                Integer.class));
    }

    @Test
    void firstMemberBecomesOwnerAndOnlyOwnerAddsPeople() {
        MemberDto first = household.addMember(null, "Wiktor", Role.CHILD); // rola ignorowana: pusty dom
        assertEquals("OWNER", first.role());

        assertThrows(HouseholdException.class, () -> household.addMember(null, "Obcy", Role.USER));
        UUID owner = id(first);
        UUID admin = id(household.addMember(owner, "Ania", Role.ADMIN));
        UUID user = id(household.addMember(owner, "Tomek", Role.USER));

        assertThrows(HouseholdException.class, () -> household.addMember(admin, "X", Role.CHILD), "admin nie dodaje osób");
        assertThrows(HouseholdException.class, () -> household.addMember(user, "X", Role.CHILD), "user nie dodaje osób");
        assertThrows(HouseholdException.class, () -> household.addMember(owner, "Drugi", Role.OWNER), "jeden właściciel");
        assertThrows(HouseholdException.class, () -> household.addMember(owner, "Gość 2", Role.GUEST), "jeden gość");
        assertThrows(HouseholdException.class, () -> household.addMember(HouseholdService.GUEST_ID, "X", Role.USER));
    }

    @Test
    void ownerAndGuestAccountsAreProtected() {
        Family f = family();
        assertThrows(HouseholdException.class, () -> household.removeMember(f.owner(), f.owner()));
        assertThrows(HouseholdException.class, () -> household.changeRole(f.owner(), f.owner(), Role.USER));
        assertThrows(HouseholdException.class, () -> household.removeMember(f.owner(), HouseholdService.GUEST_ID));
        assertThrows(HouseholdException.class, () -> household.changeRole(f.owner(), f.child(), Role.OWNER));
        assertThrows(HouseholdException.class, () -> household.changeRole(f.admin(), f.child(), Role.ADMIN));
    }

    @Test
    void removingMemberDeletesBiometrics() {
        Family f = family();
        household.removeMember(f.owner(), f.child());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM face_embeddings WHERE member_id = ?", Integer.class, f.child()));
    }

    @Test
    void childCannotAddFaceToSomeoneElse() {
        Family f = family();
        assertThrows(HouseholdException.class, () -> household.addFace(f.child(), f.owner(), face(), null));
    }

    // ------------------------------------------------------------------ uprawnienia ról

    @Test
    void rolePermissions() {
        Family f = family();
        household.setGuestMode(f.owner(), 60);
        assertTrue(household.check(f.user(), Permission.CONTROL_LOCKS).allowed());
        assertFalse(household.check(f.child(), Permission.CONTROL_LOCKS).allowed());
        assertFalse(household.check(f.child(), Permission.MANAGE_AUTOMATIONS).allowed());
        assertTrue(household.check(f.child(), Permission.CONTROL_DEVICES).allowed());
        assertTrue(household.check(HouseholdService.GUEST_ID, Permission.WATCH_TV).allowed());
        assertTrue(household.check(HouseholdService.GUEST_ID, Permission.PLAY_MUSIC).allowed());
        assertFalse(household.check(HouseholdService.GUEST_ID, Permission.CONTROL_DEVICES).allowed());
        assertTrue(household.check(f.admin(), Permission.MANAGE_RULES).allowed());
        assertFalse(household.check(f.admin(), Permission.MANAGE_MEMBERS).allowed());
    }

    @Test
    void onlyAdultsToggleGuestMode() {
        Family f = family();
        assertThrows(HouseholdException.class, () -> household.setGuestMode(f.child(), 60));
        assertTrue(household.setGuestMode(f.user(), 60).active());
        clock.plusMinutes(61);
        assertFalse(household.guestMode().active(), "Tryb Gościa sam wygasa");
        assertFalse(household.check(HouseholdService.GUEST_ID, Permission.WATCH_TV).allowed());
    }

    @Test
    void childTvHoursAndParentGrant() {
        Family f = family();
        household.setRule(f.admin(), f.child(), "hours:WATCH_TV", "16:00-19:00");

        clock.at(17, 0);
        assertTrue(household.check(f.child(), Permission.WATCH_TV).allowed());
        clock.at(20, 30);
        var denied = household.check(f.child(), Permission.WATCH_TV);
        assertFalse(denied.allowed());
        assertTrue(denied.reason().contains("16:00–19:00"), denied.reason());

        household.grant(f.owner(), f.child(), Permission.WATCH_TV, 60); // "dziś do 21:30"
        assertTrue(household.check(f.child(), Permission.WATCH_TV).allowed());
        clock.plusMinutes(61);
        assertFalse(household.check(f.child(), Permission.WATCH_TV).allowed(), "zgoda wygasa");
    }

    @Test
    void whoMaySetRules() {
        Family f = family();
        assertThrows(HouseholdException.class, () -> household.setRule(f.user(), f.child(), "hours:WATCH_TV", "16:00-19:00"));
        assertThrows(HouseholdException.class, () -> household.setRule(f.child(), f.child(), "deny:WATCH_TV", "false"));
        assertThrows(HouseholdException.class, () -> household.setRule(f.admin(), f.user(), "deny:WATCH_TV", "true"),
                "admin ogranicza tylko dzieci i gościa");
        assertThrows(HouseholdException.class, () -> household.setRule(f.owner(), f.owner(), "deny:WATCH_TV", "true"));
        assertThrows(HouseholdException.class, () -> household.setRule(f.owner(), f.child(), "deny:MANAGE_MEMBERS", "true"));
        assertThrows(HouseholdException.class, () -> household.setRule(f.owner(), f.child(), "hours:WATCH_TV", "rano"));

        household.setRule(f.owner(), f.user(), "deny:CONTROL_LOCKS", "true");
        assertFalse(household.check(f.user(), Permission.CONTROL_LOCKS).allowed());
        household.setRule(f.owner(), f.user(), "deny:CONTROL_LOCKS", "");
        assertTrue(household.check(f.user(), Permission.CONTROL_LOCKS).allowed());
    }

    @Test
    void timeWindowsAcrossMidnight() {
        assertTrue(HouseholdService.withinWindows("22:00-06:00", java.time.LocalTime.of(23, 30)));
        assertTrue(HouseholdService.withinWindows("22:00-06:00", java.time.LocalTime.of(5, 59)));
        assertFalse(HouseholdService.withinWindows("22:00-06:00", java.time.LocalTime.of(12, 0)));
        assertTrue(HouseholdService.withinWindows("07:00-08:00,16:00-19:00", java.time.LocalTime.of(7, 30)));
        assertFalse(HouseholdService.withinWindows("16:00-19:00", java.time.LocalTime.of(19, 0)));
    }

    // ------------------------------------------------------------------ Face ID i obejścia

    @Test
    void faceMatcherMatchesHumanJs() {
        float[] a = face();
        assertEquals(1.0, FaceMatcher.similarity(a, a));
        assertTrue(FaceMatcher.similarity(a, sameFace(a)) > 0.9);
        assertTrue(FaceMatcher.similarity(a, face()) < 0.62);
        assertEquals(0, FaceMatcher.similarity(a, new float[512]));
    }

    @Test
    void ownerFaceUnlocksWithFullPermissions() {
        Family f = family();
        IdentifyResult r = household.identify(List.of(sameFace(f.ownerFace())), null);
        assertFalse(r.locked());
        assertEquals("Wiktor", r.primary().name());
        assertTrue(r.permissions().contains(Permission.MANAGE_MEMBERS));
    }

    @Test
    void noFaceMeansLockedNotGuest() {
        Family f = family();
        household.setGuestMode(f.owner(), 60);
        IdentifyResult r = household.identify(List.of(), null);
        assertTrue(r.locked(), "zasłonięta twarz = blokada, nie gość");
    }

    @Test
    void childFaceIsAlwaysChildEvenWithGuestModeOn() {
        Family f = family();
        household.setGuestMode(f.owner(), 60);
        IdentifyResult r = household.identify(List.of(sameFace(f.childFace())), null);
        assertEquals("Kasia", r.primary().name());
        assertEquals(1, r.present().size(), "nie dostaje konta gościa");
    }

    @Test
    void unknownFaceWithGuestModeOffIsLocked() {
        Family f = family();
        IdentifyResult off = household.identify(List.of(face()), null);
        assertTrue(off.locked());

        household.setGuestMode(f.user(), 60);
        IdentifyResult on = household.identify(List.of(face()), null);
        assertFalse(on.locked());
        assertEquals("GUEST", on.primary().role());
        assertTrue(on.permissions().contains(Permission.WATCH_TV));
        assertFalse(on.permissions().contains(Permission.CONTROL_DEVICES));
    }

    @Test
    void childPlusGuestGetsIntersectionOfRights() {
        Family f = family();
        household.setRule(f.owner(), f.child(), "hours:WATCH_TV", "16:00-19:00");
        clock.at(20, 30);
        household.setGuestMode(f.owner(), 120);

        // kolega (nieznana twarz) obok dziecka: gość może oglądać TV, ale dziecko o 20:30 nie
        IdentifyResult r = household.identify(List.of(face(), sameFace(f.childFace())), null);
        assertFalse(r.locked());
        assertEquals(2, r.present().size());
        assertFalse(r.permissions().contains(Permission.WATCH_TV), "dziecko w kadrze = limity dziecka");
        assertFalse(r.permissions().contains(Permission.CONTROL_DEVICES), "gość w kadrze = brak sterowania");
        assertTrue(r.permissions().contains(Permission.PLAY_MUSIC));
    }

    @Test
    void parentNextToChildStillLimitedByChild() {
        Family f = family();
        IdentifyResult r = household.identify(List.of(sameFace(f.ownerFace()), sameFace(f.childFace())), null);
        assertEquals("Wiktor", r.primary().name());
        assertFalse(r.permissions().contains(Permission.CONTROL_LOCKS), "dziecko przy hubie: drzwi zablokowane");
    }

    @Test
    void preferencesEditableBySelfOnly() {
        Family f = family();
        household.setPreference(f.child(), f.child(), "preferred_temp", "21");
        assertEquals("21", household.getPreferences(f.child()).get("preferred_temp"));
        assertThrows(HouseholdException.class, () -> household.setPreference(f.user(), f.child(), "preferred_temp", "25"));
        household.setPreference(f.owner(), f.child(), "preferred_temp", "");
        assertTrue(household.getPreferences(f.child()).isEmpty());
    }
}
