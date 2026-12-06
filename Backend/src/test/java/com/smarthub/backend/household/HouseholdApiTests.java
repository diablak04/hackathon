package com.smarthub.backend.household;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Bilety sesji przez HTTP: tak, jak uzyje ich przegladarka (i jak probowaloby je obejsc dziecko). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:household_api;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(HouseholdServiceTests.ClockConfig.class)
class HouseholdApiTests {

    static final String B = "/api/v1/household";
    static final String S = HouseholdController.SESSION;

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired HouseholdServiceTests.MutableClock clock;

    MockMvc mvc;
    final Random rnd = new Random(7);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        jdbc.update("DELETE FROM household_settings");
        jdbc.update("DELETE FROM household_members WHERE is_system = FALSE");
        clock.at(12, 0);
    }

    float[] face() {
        float[] v = new float[1024];
        for (int i = 0; i < v.length; i++) v[i] = (float) (rnd.nextGaussian() * 0.3);
        return v;
    }

    float[] same(float[] base) {
        float[] v = base.clone();
        for (int i = 0; i < v.length; i++) v[i] += (float) (rnd.nextGaussian() * 0.01);
        return v;
    }

    static String arr(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) sb.append(i == 0 ? "" : ",").append(v[i]);
        return sb.append(']').toString();
    }

    ResultActions postJson(String path, String json, String session) throws Exception {
        var req = post(B + path).contentType(MediaType.APPLICATION_JSON).content(json);
        if (session != null) req.header(S, session);
        return mvc.perform(req);
    }

    String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    /** Twarze -> bilet (albo null przy blokadzie). */
    String identify(float[]... faces) throws Exception {
        StringBuilder sb = new StringBuilder("{\"faces\":[");
        for (int i = 0; i < faces.length; i++) sb.append(i == 0 ? "" : ",").append(arr(faces[i]));
        return JsonPath.read(body(postJson("/identify", sb.append("]}").toString(), null).andExpect(status().isOk())), "$.session");
    }

    record Home(String ownerSession, String ownerId, String childId, float[] ownerFace, float[] childFace) {
    }

    Home home() throws Exception {
        String setup = body(postJson("/setup", "{\"name\":\"Wiktor\"}", null).andExpect(status().isOk()));
        String os = JsonPath.read(setup, "$.session");
        String oid = JsonPath.read(setup, "$.member.id");
        float[] of = face(), cf = face();
        postJson("/members/" + oid + "/faces", "{\"embedding\":" + arr(of) + "}", os).andExpect(status().isOk());
        String child = body(postJson("/members", "{\"name\":\"Kasia\",\"role\":\"CHILD\"}", os).andExpect(status().isOk()));
        String cid = JsonPath.read(child, "$.id");
        postJson("/members/" + cid + "/faces", "{\"embedding\":" + arr(cf) + "}", os).andExpect(status().isOk());
        return new Home(os, oid, cid, of, cf);
    }

    @Test
    void setupOnlyOnceAndGivesOwnerSession() throws Exception {
        Home h = home();
        assertEquals(43, h.ownerSession().length());
        postJson("/setup", "{\"name\":\"Ktoś\"}", null).andExpect(status().isConflict());
    }

    @Test
    void noOrForgedSessionIsRejected() throws Exception {
        home();
        postJson("/members", "{\"name\":\"X\",\"role\":\"USER\"}", null).andExpect(status().isUnauthorized());
        postJson("/members", "{\"name\":\"X\",\"role\":\"USER\"}", "podrobiony-bilet").andExpect(status().isUnauthorized());
        postJson("/guest-mode", "{\"minutes\":60}", null).andExpect(status().isUnauthorized());
    }

    @Test
    void childFaceGivesChildSessionWithoutManagement() throws Exception {
        Home h = home();
        String cs = identify(same(h.childFace()));
        mvc.perform(get(B + "/session").header(S, cs)).andExpect(jsonPath("$.primary.name").value("Kasia"));
        postJson("/members", "{\"name\":\"X\",\"role\":\"USER\"}", cs).andExpect(status().isForbidden());
        postJson("/guest-mode", "{\"minutes\":60}", cs).andExpect(status().isForbidden());
        mvc.perform(put(B + "/members/" + h.childId() + "/rules").header(S, cs).contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":\"hours:WATCH_TV\",\"value\":\"\"}")).andExpect(status().isForbidden());
        // swoja preferencje moze zmienic
        mvc.perform(put(B + "/members/" + h.childId() + "/preferences").header(S, cs).contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":\"preferred_temp\",\"value\":\"21\"}")).andExpect(status().isOk());
    }

    @Test
    void childNextToParentCannotBorrowParentRights() throws Exception {
        Home h = home();
        String both = identify(same(h.ownerFace()), same(h.childFace()));
        mvc.perform(get(B + "/session").header(S, both)).andExpect(jsonPath("$.primary.name").value("Wiktor"));
        postJson("/members", "{\"name\":\"X\",\"role\":\"USER\"}", both).andExpect(status().isForbidden());
        mvc.perform(get(B + "/session/check").header(S, both).param("permission", "CONTROL_LOCKS"))
                .andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void childTvLimitThroughSession() throws Exception {
        Home h = home();
        mvc.perform(put(B + "/members/" + h.childId() + "/rules").header(S, h.ownerSession()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":\"hours:WATCH_TV\",\"value\":\"16:00-19:00\"}")).andExpect(status().isOk());
        clock.at(20, 30);
        String cs = identify(same(h.childFace()));
        mvc.perform(get(B + "/session/check").header(S, cs).param("permission", "WATCH_TV"))
                .andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void sessionExpiresAndLocks() throws Exception {
        Home h = home();
        String os = identify(same(h.ownerFace()));
        clock.plusMinutes(2);
        mvc.perform(get(B + "/session").header(S, os)).andExpect(status().isUnauthorized());

        String again = identify(same(h.ownerFace()));
        mvc.perform(delete(B + "/session").header(S, again)).andExpect(status().isNoContent());
        mvc.perform(get(B + "/session").header(S, again)).andExpect(status().isUnauthorized());
    }

    @Test
    void identifyRefreshesSameTokenAndEmptyFrameKeepsIt() throws Exception {
        Home h = home();
        String t1 = identify(same(h.ownerFace()));
        String t2 = JsonPath.read(body(postJson("/identify",
                "{\"faces\":[" + arr(same(h.ownerFace())) + "],\"session\":\"" + t1 + "\"}", null)), "$.session");
        assertEquals(t1, t2, "ten sam bilet jest odswiezany");

        // pusta klatka (odwrocona glowa w trakcie polecenia) nie wylogowuje - bilet wygasa dopiero po TTL
        String locked = body(postJson("/identify", "{\"faces\":[],\"session\":\"" + t1 + "\"}", null));
        assertNull(JsonPath.read(locked, "$.session"));
        mvc.perform(get(B + "/session").header(S, t1)).andExpect(status().isOk());

        // natychmiastowa blokada = DELETE /session
        mvc.perform(delete(B + "/session").header(S, t1)).andExpect(status().isNoContent());
        mvc.perform(get(B + "/session").header(S, t1)).andExpect(status().isUnauthorized());
    }

    @Test
    void removedMemberLosesSessionImmediately() throws Exception {
        Home h = home();
        String cs = identify(same(h.childFace()));
        mvc.perform(delete(B + "/members/" + h.childId()).header(S, h.ownerSession())).andExpect(status().isNoContent());
        mvc.perform(get(B + "/session").header(S, cs)).andExpect(status().isUnauthorized());
    }
}
