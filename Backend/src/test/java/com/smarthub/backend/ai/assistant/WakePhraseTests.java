package com.smarthub.backend.ai.assistant;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** "Hej Dom" tak, jak zapisuje je Whisper - i zwykle rozmowy, ktore NIE moga trafic do AI. */
class WakePhraseTests {

    @Test
    void stripsWakePhraseInWhisperSpellings() {
        assertEquals(Optional.of("Zgaś światło w salonie."), WakePhrase.strip("Hej, Dom! Zgaś światło w salonie."));
        assertEquals(Optional.of("Włącz bajki"), WakePhrase.strip("hey dom włącz bajki"));
        assertEquals(Optional.of("Zrób mi ciepło."), WakePhrase.strip("Hejdom, zrób mi ciepło."));
        assertEquals(Optional.of("O 19 zgaś lampkę"), WakePhrase.strip("Ej domu, o 19 zgaś lampkę"));
        assertEquals(Optional.of("Puść muzykę"), WakePhrase.strip("No hej dom puść muzykę"));
    }

    @Test
    void wakePhraseAloneMeansWaitForCommand() {
        assertEquals(Optional.of(""), WakePhrase.strip("Hej Dom."));
        assertEquals(Optional.of(""), WakePhrase.strip("Hej, dom?"));
    }

    @Test
    void ordinaryRoomTalkIsIgnored() {
        assertEquals(Optional.empty(), WakePhrase.strip("Zgaś światło w salonie."));
        assertEquals(Optional.empty(), WakePhrase.strip("Dziękuję za obejrzenie."));
        assertEquals(Optional.empty(), WakePhrase.strip("Wracam do domu o szóstej."));
        assertEquals(Optional.empty(), WakePhrase.strip("Mówiłem mu wczoraj, hej, dom jest daleko."));
        assertEquals(Optional.empty(), WakePhrase.strip(""));
    }

    /** openWakeWord juz potwierdzil slowo - obcinamy je, jesli Whisper je zapisal, reszta to polecenie. */
    @Test
    void detectedWakeWordIsStrippedFromCommand() {
        assertEquals("Zgaś światło.", WakePhrase.stripDetected("Hey Jarvis, zgaś światło."));
        assertEquals("Włącz muzykę", WakePhrase.stripDetected("Hej Dżarwis włącz muzykę"));
        assertEquals("Zgaś światło", WakePhrase.stripDetected("Jarvis, zgaś światło"));
        assertEquals("", WakePhrase.stripDetected("Hey Jarvis."));
        // Whisper nie zapisal slowa - cale nagranie to polecenie
        assertEquals("Zgaś światło w domu", WakePhrase.stripDetected("Zgaś światło w domu"));
        assertEquals("Włącz telewizor", WakePhrase.stripDetected("Włącz telewizor"));
    }
}
