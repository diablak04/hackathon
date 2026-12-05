package com.smarthub.backend.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Naturalny glos huba: neuronowe glosy Microsoftu (pl-PL-ZofiaNeural) przez darmowe narzedzie edge-tts
 * ({@code pip install edge-tts}). Backend robi MP3, tablet tylko je odtwarza - ten sam glos na kazdym urzadzeniu.
 * Gdy edge-tts nie dziala (brak pakietu, brak internetu), zwraca pusty wynik, a front mowi glosem przegladarki.
 */
@Service
public class TextToSpeechService {

    private static final Logger log = LoggerFactory.getLogger(TextToSpeechService.class);
    /** Dozwolone glosy (parametr z frontu nie trafia do linii polecen bez sprawdzenia). */
    public static final List<String> VOICES = List.of("pl-PL-ZofiaNeural", "pl-PL-MarekNeural");
    private static final int MAX_CACHE = 200;

    private final String python;
    private final String defaultVoice;
    private final String rate;
    /** "Hej, Wiktor!", "Słucham, Wiktor?" i powtarzalne potwierdzenia - z pamieci, bez czekania. */
    private final Map<String, byte[]> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) {
            return size() > MAX_CACHE;
        }
    };
    private volatile boolean warned;

    public TextToSpeechService(@Value("${hub.tts.python:python}") String python,
                               @Value("${hub.tts.voice:pl-PL-ZofiaNeural}") String defaultVoice,
                               @Value("${hub.tts.rate:+5%}") String rate) {
        this.python = python;
        this.defaultVoice = VOICES.contains(defaultVoice) ? defaultVoice : VOICES.get(0);
        this.rate = rate;
    }

    /** MP3 z tekstem; pusty = brak edge-tts / blad (front uzyje glosu przegladarki). */
    public Optional<byte[]> synthesize(String text, String voice) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        if (t.isEmpty() || t.length() > 500) return Optional.empty();
        String v = voice != null && VOICES.contains(voice) ? voice : defaultVoice;
        String key = v + "|" + t;
        synchronized (cache) {
            byte[] hit = cache.get(key);
            if (hit != null) return Optional.of(hit);
        }
        Path out = null;
        try {
            out = Files.createTempFile("hub-tts-", ".mp3");
            Process p = new ProcessBuilder(python, "-m", "edge_tts", "--voice", v, "--rate", rate,
                    "--text", t, "--write-media", out.toString())
                    .redirectErrorStream(true)
                    .start();
            byte[] logOut = p.getInputStream().readAllBytes();
            if (!p.waitFor(15, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return Optional.empty();
            }
            byte[] mp3 = Files.readAllBytes(out);
            if (p.exitValue() != 0 || mp3.length == 0) {
                if (!warned) {
                    warned = true;
                    log.warn("edge-tts nie dziala (pip install edge-tts?) - glos przegladarki. {}",
                            new String(logOut).lines().reduce((a, b) -> b).orElse(""));
                }
                return Optional.empty();
            }
            warned = false;
            synchronized (cache) {
                cache.put(key, mp3);
            }
            return Optional.of(mp3);
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                log.warn("edge-tts niedostepne: {}", e.getMessage());
            }
            return Optional.empty();
        } finally {
            if (out != null) {
                try {
                    Files.deleteIfExists(out);
                } catch (Exception ignored) {
                    // plik tymczasowy
                }
            }
        }
    }
}
