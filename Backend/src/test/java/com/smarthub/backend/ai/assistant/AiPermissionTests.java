package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.ai.home.SmartHomeAdapter;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI nie obejdzie uprawnien z bazy: ani przez narzedzia modelu, ani przez parser zapasowy.
 * Bez modelu (hub.ai.provider=none) - polecenia obsluguje parser zapasowy, narzedzia wolamy bezposrednio.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:aiperm;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hub.ai.provider=none"
})
@ActiveProfiles("test")
class AiPermissionTests {

    static class MutableClock extends Clock {
        Instant now = Instant.now();
        final ZoneId zone = ZoneId.of("Europe/Warsaw");

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return now; }

        void at(int hour, int minute) {
            now = ZonedDateTime.now(zone).withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant();
        }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @Autowired AssistantService assistant;
    @Autowired AiTools tools;
    @Autowired HouseholdService household;
    @Autowired SmartHomeAdapter home;
    @Autowired AutomationService automations;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    UUID owner;
    UUID child;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM household_settings");
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
        clock.at(12, 0);
        home.resetDemo();
        automations.clear();
        assistant.forgetRecent();
        owner = UUID.fromString(household.addMember(null, "Wiktor", null).id());
        child = UUID.fromString(household.addMember(owner, "Zosia", Role.CHILD).id());
    }

    AssistantService.Reply say(String text, String name, String role, List<UUID> present) {
        UUID primary = present.isEmpty() ? null : present.get(0);
        return assistant.handle(text, new Speaker(primary, name, role, present), "Salon");
    }

    boolean isOn(String id) {
        return home.byId(id).orElseThrow().isOn;
    }

    /** Dwie karty / dwa tablety uslyszaly to samo: polecenie wykonuje sie raz, druga kopia dostaje "duplicate". */
    @Test
    void sameCommandTwiceInARowRunsOnce() {
        AssistantService.Reply first = say("zgaś lampę główną", "Wiktor", "OWNER", List.of(owner));
        assertTrue(first.ok(), first.reply());
        assertFalse(isOn("l1"));
        home.apply("l1", true, null, "test"); // gdyby druga kopia sie wykonala, lampa znowu by zgasla
        AssistantService.Reply second = say("Zgaś lampę główną.", "Wiktor", "OWNER", List.of(owner));
        assertEquals(AssistantService.DUPLICATE, second.source());
        assertTrue(isOn("l1"), "druga kopia nie wykonana");
        // inna osoba mowi to samo - to osobne polecenie
        assertTrue(say("zgaś lampę główną", "Zosia", "CHILD", List.of(child)).ok());
        assertFalse(isOn("l1"));
    }

    @Test
    void lockedHubDoesNothing() {
        AssistantService.Reply r = say("zapal lampkę nocną", null, null, List.of());
        assertFalse(r.ok());
        assertFalse(isOn("l3"));
        assertTrue(r.reply().contains("zablokowany"));
    }

    @Test
    void childCannotOpenDoorButParentCan() {
        AssistantService.Reply r = say("otwórz drzwi", "Zosia", "CHILD", List.of(child));
        assertFalse(r.ok(), r.reply());
        assertTrue(isOn("d1"), "zamek nadal zamkniety");

        // rodzic z dzieckiem obok: czesc wspolna praw -> tez nie
        assertFalse(say("otwórz drzwi", "Wiktor", "OWNER", List.of(owner, child)).ok());
        assertTrue(isOn("d1"));

        AssistantService.Reply ok = say("otwórz drzwi", "Wiktor", "OWNER", List.of(owner));
        assertTrue(ok.ok(), ok.reply());
        assertFalse(isOn("d1"));
    }

    @Test
    void childLightsAllowedAutomationsNot() {
        assertTrue(say("zapal lampkę nocną", "Zosia", "CHILD", List.of(child)).ok());
        assertTrue(isOn("l3"));

        AssistantService.Reply r = say("o 19 zgaś światło", "Zosia", "CHILD", List.of(child));
        assertFalse(r.ok(), r.reply());
        assertTrue(automations.active().isEmpty());

        assertTrue(say("o 19 zgaś światło", "Wiktor", "OWNER", List.of(owner)).ok());
        assertEquals(1, automations.active().size());
    }

    @Test
    void tvHoursCannotBeBypassedThroughTheTvDevice() {
        household.setRule(owner, child, "hours:WATCH_TV", "16:00-19:00");
        ToolContext ctx = new ToolContext(Map.of(AiTools.TURN,
                TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "włącz bajki", "llm")));

        assertTrue(tools.watchTv("kids", ctx).startsWith("DENIED"));
        assertTrue(tools.controlDevice("tv1", true, null, ctx).startsWith("DENIED"));
        assertFalse(isOn("tv1"));
        // wylaczyc wolno zawsze
        assertTrue(tools.controlDevice("tv1", false, null, ctx).startsWith("OK"));

        clock.at(17, 0);
        assertTrue(tools.controlDevice("tv1", true, null, ctx).startsWith("OK"));
        assertTrue(isOn("tv1"));
    }

    @Test
    void childAddsOwnTasksOnly() {
        ToolContext ctx = new ToolContext(Map.of(AiTools.TURN,
                TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "dodaj zadanie", "llm")));
        assertTrue(tools.addTask("Posprzątać pokój", null, "Wieczór", ctx).startsWith("OK"));
        assertTrue(tools.addTask("Wynieść śmieci", "Wiktor", null, ctx).startsWith("DENIED"));

        ToolContext parent = new ToolContext(Map.of(AiTools.TURN,
                TurnContext.of(Speaker.alone(owner, "Wiktor", "OWNER"), "Salon", "dodaj zadanie", "llm")));
        assertTrue(tools.addTask("Odrobić lekcje", "Zosia", null, parent).startsWith("OK"));
    }

    @Test
    void preferencesAreRememberedPerSpeakerAndNotForGuestsOrLockedHub() {
        ToolContext me = new ToolContext(Map.of(AiTools.TURN,
                TurnContext.of(Speaker.alone(owner, "Wiktor", "OWNER"), "Salon", "zapamiętaj 21 stopni", "llm")));
        assertTrue(tools.rememberPreference("Temperatura", "21", me).startsWith("OK"));
        assertTrue(tools.rememberPreference("jasność", "40", me).startsWith("OK"));
        assertEquals("21", household.getPreferences(owner).get("temperatura"));
        assertEquals("40", household.getPreferences(owner).get("jasnosc"));

        TurnContext next = TurnContext.of(Speaker.alone(owner, "Wiktor", "OWNER"), "Salon", "zrób mi ciepło", "llm");
        assertEquals("jasnosc=40, temperatura=21", tools.describePreferences(next));
        assertEquals("brak", tools.describePreferences(
                TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "x", "llm")), "preferencje sa osobiste");
        assertEquals("jasnosc=40, radio=lofi (domyślna), temperatura=21", tools.effectivePreferences(next));
        assertTrue(tools.effectivePreferences(TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "x", "llm"))
                .contains("temperatura=22 (domyślna)"));

        ToolContext locked = new ToolContext(Map.of(AiTools.TURN, TurnContext.of(Speaker.LOCKED, "Salon", "x", "llm")));
        assertTrue(tools.rememberPreference("temperatura", "30", locked).startsWith("DENIED"));
        assertEquals("21", household.getPreferences(owner).get("temperatura"));
    }

    @Test
    void deniedTvOutsideHoursOffersPinAndWorksAfterParentApproval() {
        household.setRule(owner, child, "hours:WATCH_TV", "16:00-19:00");
        household.setPin(owner, owner, "1234");
        TurnContext turn = TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "włącz bajki", "llm");
        ToolContext ctx = new ToolContext(Map.of(AiTools.TURN, turn));

        assertTrue(tools.watchTv("kids", ctx).startsWith("DENIED"));
        assertEquals(List.of("WATCH_TV"), turn.approvable(), "front pokaze PIN rodzica dla telewizji");

        household.approveWithPin(List.of(child), "1234", com.smarthub.backend.household.Permission.WATCH_TV, 30);
        ToolContext again = new ToolContext(Map.of(AiTools.TURN,
                TurnContext.of(Speaker.alone(child, "Zosia", "CHILD"), "Salon", "włącz bajki", "llm")));
        assertFalse(tools.watchTv("kids", again).startsWith("DENIED"), "po zgodzie rodzica bajki dzialaja");

        // zablokowany hub nie proponuje PIN-u (najpierw twarz)
        TurnContext locked = TurnContext.of(Speaker.LOCKED, "Salon", "włącz bajki", "llm");
        assertTrue(tools.watchTv("kids", new ToolContext(Map.of(AiTools.TURN, locked))).startsWith("DENIED"));
        assertTrue(locked.approvable().isEmpty());
    }
}
