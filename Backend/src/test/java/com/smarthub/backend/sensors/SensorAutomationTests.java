package com.smarthub.backend.sensors;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationRepository;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ESP32 wysyla temperature -> automatyzacja "gdy spadnie ponizej 20, wlacz ogrzewanie". */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:sensors;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hub.ai.provider=none",
        "hub.sensors.key=test-key"
})
@ActiveProfiles("test")
class SensorAutomationTests {

    @LocalServerPort int port;
    @Autowired AutomationService automations;
    @Autowired AutomationRepository repo;
    @Autowired SensorService sensors;
    @Autowired HomePort home;
    @Autowired HubClock clock;

    @BeforeEach
    void clean() {
        automations.clear();
        home.apply("t1", false, null, "test");
    }

    Automation heatBelow(double t) {
        Automation a = new Automation();
        a.triggerType = "temp";
        a.tempOp = "below";
        a.tempValue = t;
        a.repeat = "always"; // AiTools: domyslnie "za kazdym razem", "once" gdy ktos powie "tylko raz"
        a.command = "gdy spadnie poniżej 20 stopni włącz ogrzewanie";
        a.actions = new ArrayList<>(List.of(new Automation.Action("t1", true, null)));
        return a;
    }

    int post(String key, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/sensors/readings"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (key != null) b.header("X-Sensor-Key", key);
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    boolean heating() {
        return home.byId("t1").orElseThrow().isOn;
    }

    @Test
    void readingWithoutOrWithWrongKeyIsRejected() throws Exception {
        String body = "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":21.3}";
        assertEquals(401, post(null, body));
        assertEquals(401, post("zly", body));
        assertEquals(200, post("test-key", body));
        assertEquals(400, post("test-key", "{\"sensorId\":\"esp 1!\",\"temperature\":21}"));
        assertEquals(400, post("test-key", "{\"sensorId\":\"esp1\",\"temperature\":500}"));
        assertTrue(sensors.describe().contains("21,3°C"), sensors.describe());
    }

    @Test
    void heatingTurnsOnBelowThresholdAndRearmsOnlyAfterWarmingUp() throws Exception {
        assertNull(automations.create(heatBelow(20)));
        Automation a = automations.active().getFirst();
        assertEquals("always", a.repeat);
        assertTrue(a.summary.startsWith("Zawsze gdy temperatura spadnie poniżej 20,0°C"), a.summary);

        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":21}");
        assertTrue(!heating(), "21°C - jeszcze nie grzejemy");

        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":19.6}");
        assertTrue(heating(), "19,6°C -> ogrzewanie wlaczone");

        // ktos recznie wylacza; temperatura dalej ponizej progu - nie wlaczamy co odczyt
        home.apply("t1", false, null, "test");
        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":19.4}");
        assertTrue(!heating());

        // wraca powyzej progu + histereza, potem znowu spada -> dziala ponownie
        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":20.6}");
        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":19.8}");
        assertTrue(heating());
        assertEquals("active", a.status);
    }

    @Test
    void onceRuleFinishesAndSurvivesRestart() throws Exception {
        Automation a = heatBelow(18.5);
        a.repeat = "once";
        a.tempRoom = "Sypialnia";
        assertNull(automations.create(a));

        Automation loaded = new AutomationService(home, clock, repo).active().stream()
                .filter(x -> x.id.equals(a.id)).findFirst().orElseThrow();
        assertEquals("temp", loaded.triggerType);
        assertEquals("below", loaded.tempOp);
        assertEquals(18.5, loaded.tempValue);
        assertEquals("Sypialnia", loaded.tempRoom);

        // czujnik z innego pokoju nie wyzwala
        post("test-key", "{\"sensorId\":\"esp1\",\"room\":\"Salon\",\"temperature\":15}");
        assertTrue(!heating());
        post("test-key", "{\"sensorId\":\"esp2\",\"room\":\"Sypialnia\",\"temperature\":18}");
        assertTrue(heating());
        assertEquals("done", a.status);
    }
}
