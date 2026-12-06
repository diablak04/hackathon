package com.smarthub.backend.automation;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.household.HouseholdService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Automatyzacje przezywaja restart backendu (tabela automations, V4). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:autom;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hub.ai.provider=none"
})
@ActiveProfiles("test")
class AutomationPersistenceTests {

    @Autowired AutomationService automations;
    @Autowired AutomationRepository repo;
    @Autowired HomePort home;
    @Autowired HubClock clock;
    @Autowired HouseholdService household;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        automations.clear();
        clock.reset();
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
    }

    /** Nowa instancja serwisu = to, co dzieje sie po restarcie backendu. */
    AutomationService restart() {
        return new AutomationService(home, clock, repo);
    }

    Automation lightsOff(String trigger, String time, Integer delay, String repeat) {
        Automation a = new Automation();
        a.triggerType = trigger;
        a.time = time;
        a.delaySeconds = delay;
        a.repeat = repeat;
        a.command = "zgaś światło";
        a.actions = new ArrayList<>(List.of(new Automation.Action("l1", false, null)));
        return a;
    }

    @Test
    void activeAutomationSurvivesRestartWithOwner() {
        UUID owner = UUID.fromString(household.addMember(null, "Wiktor", null).id());
        Automation a = lightsOff("in", null, 3600, "once");
        a.ownerId = owner;
        a.ownerName = "Wiktor";
        assertNull(automations.create(a));

        AutomationService after = restart();
        assertEquals(1, after.active().size());
        Automation loaded = after.active().get(0);
        assertEquals(a.id, loaded.id);
        assertEquals(owner, loaded.ownerId);
        assertEquals("l1", loaded.actions.get(0).deviceId());
        assertEquals(Boolean.FALSE, loaded.actions.get(0).on());
        assertEquals(a.nextFire, loaded.nextFire);
    }

    @Test
    void cancelledStaysCancelled() {
        Automation a = lightsOff("in", null, 3600, "once");
        automations.create(a);
        assertTrue(automations.cancel(a.id));
        assertTrue(restart().active().isEmpty());
        assertEquals("cancelled", restart().list().get(0).status);
    }

    @Test
    void missedWhileDownIsNotFiredLate() {
        Automation once = lightsOff("in", null, 60, "once");
        Automation daily = lightsOff("at", "07:00", null, "daily");
        automations.create(once);
        automations.create(daily);
        // backend "wylaczony" przez 2 dni: przesuwamy terminy w bazie w przeszlosc
        jdbc.update("UPDATE automations SET next_fire = DATEADD('DAY', -2, next_fire)");

        AutomationService after = restart();
        assertEquals(List.of(daily.id), after.active().stream().map(x -> x.id).toList());
        assertTrue(after.active().get(0).nextFire.isAfter(clock.now()), "codzienna przesunieta na kolejny termin");
        assertEquals("missed", after.list().stream().filter(x -> x.id.equals(once.id)).findFirst().orElseThrow().status);
    }

    @Test
    void deletingOwnerKeepsAutomation() {
        UUID owner = UUID.fromString(household.addMember(null, "Wiktor", null).id());
        Automation a = lightsOff("in", null, 3600, "once");
        a.ownerId = owner;
        automations.create(a);
        jdbc.update("DELETE FROM household_members WHERE id = ?", owner);
        Automation loaded = restart().active().get(0);
        assertNull(loaded.ownerId);
    }
}
