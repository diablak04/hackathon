package com.smarthub.backend;

import com.smarthub.backend.ai.AudioWavUtils;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
class HubBackendApplicationTests {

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
}
