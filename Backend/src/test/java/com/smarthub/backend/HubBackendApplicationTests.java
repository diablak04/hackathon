package com.smarthub.backend;

import com.smarthub.backend.ai.AudioWavUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class HubBackendApplicationTests {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Test
    void contextLoads() {
    }

    @Test
    void pcmToWavPrependsValidHeader() {
        byte[] pcm = new byte[]{1, 2, 3, 4};
        byte[] wav = AudioWavUtils.pcmToWav(pcm, 16_000, 1, 16);
        assertEquals(48, wav.length);
        assertEquals('R', (char) wav[0]);
        assertEquals('I', (char) wav[1]);
        assertEquals('F', (char) wav[2]);
        assertEquals('F', (char) wav[3]);
        assertEquals('W', (char) wav[8]);
        assertEquals('A', (char) wav[9]);
        assertEquals('V', (char) wav[10]);
        assertEquals('E', (char) wav[11]);
    }

    @Test
    void corsAllowsFrontendOriginAndDevicesEndpointWorks() throws Exception {
        MockMvc mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        String frontendOrigin = "http://10.150.160.108:56767";

        mockMvc.perform(options("/api/v1/devices")
                        .header("Origin", frontendOrigin)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", frontendOrigin));

        mockMvc.perform(get("/api/v1/devices")
                        .header("Origin", frontendOrigin))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", frontendOrigin))
                .andExpect(jsonPath("$[0].id").exists());

        // Sterowanie wymaga biletu Face ID (X-Hub-Session); bez niego 401 z powodem - z naglowkiem CORS,
        // zeby front mogl pokazac komunikat. Scenariusze z biletem: household/ManualControlGuardTests.
        mockMvc.perform(post("/api/v1/devices/l1/toggle")
                        .header("Origin", frontendOrigin))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", frontendOrigin))
                .andExpect(jsonPath("$.error").exists());
    }
}
