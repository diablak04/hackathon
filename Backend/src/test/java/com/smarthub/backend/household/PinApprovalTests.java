package com.smarthub.backend.household;

import com.smarthub.backend.household.HouseholdDtos.PinApproval;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PIN rodzica: dziecko przy hubie prosi o TV po godzinach, rodzic wpisuje PIN. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pin;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hub.ai.provider=none"
})
@ActiveProfiles("test")
@Import(HouseholdServiceTests.ClockConfig.class)
class PinApprovalTests {

    @Autowired HouseholdService household;
    @Autowired HouseholdServiceTests.MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    UUID owner;
    UUID admin;
    UUID child;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM household_settings");
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
        clock.at(20, 0);
        owner = UUID.fromString(household.addMember(null, "Wiktor", null).id());
        admin = UUID.fromString(household.addMember(owner, "Ania", Role.ADMIN).id());
        child = UUID.fromString(household.addMember(owner, "Zosia", Role.CHILD).id());
        household.setRule(owner, child, "hours:WATCH_TV", "16:00-19:00");
    }

    @Test
    void pinIsHashedAndOnlyParentsSetTheirOwn() {
        assertTrue(household.setPin(owner, owner, "1234"));
        String hash = jdbc.queryForObject("SELECT pin_hash FROM household_members WHERE id = ?", String.class, owner);
        assertNotEquals("1234", hash);
        assertTrue(hash.startsWith("$2"), "BCrypt");
        assertTrue(household.getMember(owner).hasPin());

        assertThrows(HouseholdException.class, () -> household.setPin(owner, admin, "1111"), "tylko swoj");
        assertThrows(HouseholdException.class, () -> household.setPin(admin, admin, "12"), "za krotki");
        assertFalse(household.setPin(owner, owner, ""), "pusty = usuniety");
    }

    /** Ekran blokady: kazdy domownik loguje sie swoim PIN-em; PIN dziecka nie daje zgod rodzica. */
    @Test
    void everyoneLogsInWithOwnPin() {
        household.setPin(owner, owner, "1234");
        assertTrue(household.setPin(child, child, "5555"), "dziecko tez ma PIN do logowania");
        assertThrows(HouseholdException.class, () -> household.setPin(admin, admin, "5555"), "PIN unikalny w domu");

        var w = household.loginWithPin("1234");
        assertFalse(w.locked());
        assertEquals("Wiktor", w.primary().name());
        assertTrue(w.permissions().contains(Permission.MANAGE_MEMBERS));

        var z = household.loginWithPin("5555");
        assertEquals("Zosia", z.primary().name());
        assertFalse(z.permissions().contains(Permission.MANAGE_MEMBERS));
        assertThrows(HouseholdException.class,
                () -> household.approveWithPin(List.of(child), "5555", Permission.WATCH_TV, 30), "PIN dziecka to nie PIN rodzica");
        assertThrows(HouseholdException.class, () -> household.loginWithPin("0000"));
    }

    @Test
    void parentPinUnlocksTvForChildOnly() {
        household.setPin(admin, admin, "4321");
        assertFalse(household.check(child, Permission.WATCH_TV).allowed());

        PinApproval ok = household.approveWithPin(List.of(child), "4321", Permission.WATCH_TV, 60);
        assertEquals("Ania", ok.approvedBy());
        assertEquals(List.of("Zosia"), ok.grantedTo());
        assertTrue(household.check(child, Permission.WATCH_TV).allowed());

        clock.plusMinutes(61);
        assertFalse(household.check(child, Permission.WATCH_TV).allowed(), "zgoda wygasa");
    }

    @Test
    void wrongPinsLockTheKeypad() {
        household.setPin(owner, owner, "1234");
        for (int i = 0; i < HouseholdService.PIN_MAX_FAILURES - 1; i++) {
            HouseholdException e = assertThrows(HouseholdException.class,
                    () -> household.approveWithPin(List.of(child), "0000", Permission.WATCH_TV, 30));
            assertEquals("Zły PIN.", e.getMessage());
        }
        assertThrows(HouseholdException.class, () -> household.approveWithPin(List.of(child), "9999", Permission.WATCH_TV, 30));
        // zablokowane - nawet dobry PIN nie przejdzie
        HouseholdException locked = assertThrows(HouseholdException.class,
                () -> household.approveWithPin(List.of(child), "1234", Permission.WATCH_TV, 30));
        assertTrue(locked.getMessage().contains("Za dużo"));
        assertFalse(household.check(child, Permission.WATCH_TV).allowed());

        clock.plusMinutes(HouseholdService.PIN_LOCK_MINUTES + 1);
        assertEquals(List.of("Zosia"), household.approveWithPin(List.of(child), "1234", Permission.WATCH_TV, 30).grantedTo());
    }

    @Test
    void managementCannotBeApprovedByPin() {
        household.setPin(owner, owner, "1234");
        assertThrows(HouseholdException.class,
                () -> household.approveWithPin(List.of(child), "1234", Permission.MANAGE_MEMBERS, 30));
    }
}
