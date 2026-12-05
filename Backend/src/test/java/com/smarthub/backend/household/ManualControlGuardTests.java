package com.smarthub.backend.household;

import com.jayway.jsonpath.JsonPath;
import com.smarthub.backend.ai.home.SmartHomeAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Przyciski frontu (REST kolegow: devices, tv, radio, tasks) podlegaja tym samym uprawnieniom co AI. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:manual_guard;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hub.ai.provider=none"
})
@ActiveProfiles("test")
@Import(HouseholdServiceTests.ClockConfig.class)
class ManualControlGuardTests {

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired HouseholdServiceTests.MutableClock clock;
    @Autowired SmartHomeAdapter home;

    MockMvc mvc;
    final Random rnd = new Random(11);
    String owner;
    String child;
    String childId;
    float[] childFace;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        jdbc.update("DELETE FROM household_settings");
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
        clock.at(12, 0);
        home.resetDemo();

        String setup = body(send(post("/api/v1/household/setup"), "{\"name\":\"Wiktor\"}", null));
        owner = JsonPath.read(setup, "$.session");
        String cid = childId = JsonPath.read(body(send(post("/api/v1/household/members"), "{\"name\":\"Zosia\",\"role\":\"CHILD\"}", owner)), "$.id");
        float[] cf = childFace = new float[1024];
        for (int i = 0; i < cf.length; i++) cf[i] = (float) (rnd.nextGaussian() * 0.3);
        send(post("/api/v1/household/members/" + cid + "/faces"), "{\"embedding\":" + arr(cf) + "}", owner).andExpect(status().isOk());
        send(put("/api/v1/household/members/" + cid + "/rules"), "{\"key\":\"hours:WATCH_TV\",\"value\":\"16:00-19:00\"}", owner)
                .andExpect(status().isOk());
        child = JsonPath.read(body(send(post("/api/v1/household/identify"), "{\"faces\":[" + arr(cf) + "]}", null)), "$.session");
    }

    static String arr(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) sb.append(i == 0 ? "" : ",").append(v[i]);
        return sb.append(']').toString();
    }

    ResultActions send(MockHttpServletRequestBuilder req, String json, String session) throws Exception {
        if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
        if (session != null) req.header(HubGuard.HEADER, session);
        return mvc.perform(req);
    }

    static String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    boolean isOn(String id) {
        return home.byId(id).orElseThrow().isOn;
    }

    @Test
    void noTicketNoControlButReadingIsFine() throws Exception {
        send(get("/api/v1/devices"), null, null).andExpect(status().isOk());
        send(post("/api/v1/devices/l3/toggle"), "{\"isOn\":true}", null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").exists());
        assertFalse(isOn("l3"));
        send(post("/api/v1/devices/l3/toggle"), "{\"isOn\":true}", "sfalszowany-bilet").andExpect(status().isUnauthorized());
    }

    @Test
    void childLightsYesDoorNo() throws Exception {
        send(post("/api/v1/devices/l3/toggle"), "{\"isOn\":true}", child).andExpect(status().isOk());
        assertTrue(isOn("l3"));
        send(post("/api/v1/devices/d1/toggle"), "{\"isOn\":false}", child).andExpect(status().isForbidden());
        assertTrue(isOn("d1"), "zamek nadal zamkniety");
        send(post("/api/v1/devices/d1/toggle"), "{\"isOn\":false}", owner).andExpect(status().isOk());
        assertFalse(isOn("d1"));
    }

    @Test
    void tvHoursApplyToPowerButtonAndLiveTv() throws Exception {
        send(post("/api/v1/devices/tv1/toggle"), "{\"isOn\":true}", child).andExpect(status().isForbidden());
        send(post("/api/v1/devices/tv1/toggle"), null, child).andExpect(status().isForbidden()); // przelacz = wlacz
        send(post("/api/v1/tv/watch"), "{}", child)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("16:00")));
        send(post("/api/v1/tv/stop"), null, child).andExpect(status().isOk());
        clock.at(17, 0); // 5 h pozniej bilet dawno wygasl - dziecko znow patrzy w kamere
        child = JsonPath.read(body(send(post("/api/v1/household/identify"), "{\"faces\":[" + arr(childFace) + "]}", null)), "$.session");
        send(post("/api/v1/devices/tv1/toggle"), "{\"isOn\":true}", child).andExpect(status().isOk());
    }

    @Test
    void childOwnTasksOnly() throws Exception {
        send(post("/api/v1/tasks"), "{\"title\":\"Posprzątać pokój\"}", child)
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner").value("Zosia"));
        send(post("/api/v1/tasks"), "{\"title\":\"Wynieść śmieci\",\"owner\":\"Wiktor\"}", child).andExpect(status().isForbidden());
        send(post("/api/v1/tasks"), "{\"title\":\"Odrobić lekcje\",\"owner\":\"Zosia\"}", owner).andExpect(status().isOk());
        send(patch("/api/v1/devices/l1/value"), "{\"value\":30}", child).andExpect(status().isOk());
    }

    @Test
    void tasksBelongToMembersById() throws Exception {
        String forZosia = body(send(post("/api/v1/tasks"), "{\"title\":\"Odrobić lekcje\",\"owner\":\"zosia\"}", owner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.ownerId").value(childId)));
        String forWiktor = JsonPath.read(body(send(post("/api/v1/tasks"), "{\"title\":\"Zapłacić rachunki\"}", owner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner").value("Wiktor"))), "$.id");

        String mine = body(send(get("/api/v1/tasks/mine"), null, child).andExpect(status().isOk()));
        assertTrue(mine.contains("Odrobić lekcje"));
        assertFalse(mine.contains("Zapłacić rachunki"));

        // dziecko odhacza swoje, ale nie cudze
        send(patch("/api/v1/tasks/" + JsonPath.read(forZosia, "$.id") + "/toggle"), null, child).andExpect(status().isOk());
        send(patch("/api/v1/tasks/" + forWiktor + "/toggle"), null, child).andExpect(status().isForbidden());
        send(get("/api/v1/tasks/mine"), null, null).andExpect(status().isUnauthorized());
    }
}
