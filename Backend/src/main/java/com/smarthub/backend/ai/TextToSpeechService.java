package com.smarthub.backend.ai;

import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Writer;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Naturalny glos huba: neuronowe glosy Microsoftu (pl-PL-ZofiaNeural) przez darmowe narzedzie edge-tts
 * ({@code pip install edge-tts}). Staly proces Pythona (tts/edge_tts_worker.py) - bez startu przy kazdym zdaniu,
 * a MP3 leci strumieniowo: tablet zaczyna mowic od pierwszego kawalka. Powtarzalne zdania sa w pamieci.
 * Gdy edge-tts nie dziala (brak pakietu, brak internetu) -> pusty wynik, front mowi glosem przegladarki.
 */
@Service
public class TextToSpeechService {

    private static final Logger log = LoggerFactory.getLogger(TextToSpeechService.class);
    /** Dozwolone glosy (parametr z frontu nie trafia dalej bez sprawdzenia). */
    public static final List<String> VOICES = List.of("pl-PL-ZofiaNeural", "pl-PL-MarekNeural");
    private static final int MAX_CACHE = 200;

    private final ObjectMapper json;
    private final String python;
    private final String defaultVoice;
    private final String rate;
    private final Semaphore busy = new Semaphore(1); // jeden proces = jedno zdanie naraz
    private final Map<String, byte[]> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) {
            return size() > MAX_CACHE;
        }
    };

    private Process worker;
    private BufferedReader out;
    private Writer in;
    private long retryAfter;

    public TextToSpeechService(ObjectMapper json,
                               @Value("${hub.tts.python:python}") String python,
                               @Value("${hub.tts.voice:pl-PL-ZofiaNeural}") String defaultVoice,
                               @Value("${hub.tts.rate:+5%}") String rate) {
        this.json = json;
        this.python = python;
        this.defaultVoice = VOICES.contains(defaultVoice) ? defaultVoice : VOICES.get(0);
        this.rate = rate;
    }

    /** Rozpoczete zdanie: pierwszy kawalek juz jest (wiec wiadomo, ze sie udalo), reszte wysyla {@link #writeTo}. */
    public interface Speech {
        void writeTo(OutputStream target) throws java.io.IOException;
    }

    /**
     * Zaczyna mowic; pusty = brak glosu (front uzyje przegladarki). Zwrocone zdanie TRZEBA wypisac
     * ({@link Speech#writeTo}) - do tego czasu proces jest zajety.
     */
    public Optional<Speech> start(String text, String voice) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        if (t.isEmpty() || t.length() > 500) return Optional.empty();
        String v = voice != null && VOICES.contains(voice) ? voice : defaultVoice;
        String key = v + "|" + t;
        synchronized (cache) {
            byte[] hit = cache.get(key);
            if (hit != null) return Optional.of(target -> target.write(hit));
        }
        try {
            if (!busy.tryAcquire(20, TimeUnit.SECONDS)) return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
        boolean handedOver = false;
        try {
            if (!ensureWorker()) return Optional.empty();
            in.write(json.writeValueAsString(Map.of("text", t, "voice", v, "rate", rate)) + "\n");
            in.flush();
            String first = out.readLine();
            if (first == null || !first.startsWith("A ")) {
                if (first == null) stopWorker();
                else log.warn("edge-tts: {}", first);
                return Optional.empty();
            }
            byte[] firstChunk = Base64.getDecoder().decode(first.substring(2));
            handedOver = true;
            return Optional.of(target -> {
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                boolean complete = false;
                try {
                    all.write(firstChunk);
                    target.write(firstChunk);
                    target.flush();
                    String line;
                    while ((line = out.readLine()) != null) {
                        if (line.startsWith("A ")) {
                            byte[] chunk = Base64.getDecoder().decode(line.substring(2));
                            all.write(chunk);
                            target.write(chunk);
                            target.flush();
                        } else {
                            complete = line.equals("E");
                            break;
                        }
                    }
                    if (complete) {
                        synchronized (cache) {
                            cache.put(key, all.toByteArray());
                        }
                    }
                } finally {
                    if (!complete) drain();
                    busy.release();
                }
            });
        } catch (Exception e) {
            log.warn("edge-tts niedostepne: {}", e.getMessage());
            stopWorker();
            return Optional.empty();
        } finally {
            if (!handedOver) busy.release();
        }
    }

    /** Cale MP3 naraz (testy, krotkie zdania). */
    public Optional<byte[]> synthesize(String text, String voice) {
        return start(text, voice).map(s -> {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try {
                s.writeTo(b);
            } catch (Exception e) {
                return null;
            }
            return b.toByteArray();
        });
    }

    /** Klient przerwal (np. nowe zdanie) - doczytaj reszte, zeby nastepne zdanie nie dostalo cudzych kawalkow. */
    private void drain() {
        try {
            String line;
            while ((line = out.readLine()) != null && line.startsWith("A ")) {
                // pomijamy
            }
        } catch (Exception e) {
            stopWorker();
        }
    }

    private boolean ensureWorker() throws Exception {
        if (worker != null && worker.isAlive()) return true;
        if (System.currentTimeMillis() < retryAfter) return false;
        Path script = Files.createTempFile("hub-edge-tts-", ".py");
        try (InputStream s = getClass().getResourceAsStream("/tts/edge_tts_worker.py")) {
            if (s == null) return false;
            Files.copy(s, script, StandardCopyOption.REPLACE_EXISTING);
        }
        script.toFile().deleteOnExit();
        ProcessBuilder pb = new ProcessBuilder(python, "-u", script.toString());
        pb.environment().put("PYTHONIOENCODING", "utf-8");
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        worker = pb.start();
        out = new BufferedReader(new InputStreamReader(worker.getInputStream(), StandardCharsets.UTF_8));
        in = new OutputStreamWriter(worker.getOutputStream(), StandardCharsets.UTF_8);
        String ready = out.readLine();
        if (!"R".equals(ready)) {
            log.warn("edge-tts nie wystartowal (pip install edge-tts?) - glos przegladarki");
            stopWorker();
            retryAfter = System.currentTimeMillis() + 60_000;
            return false;
        }
        log.info("Glos huba: edge-tts gotowy ({})", defaultVoice);
        return true;
    }

    /** Start procesu glosu razem z backendem - pierwsze "Hej, Wiktor!" bez czekania na Pythona. */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    void warmUp() {
        Thread.ofVirtual().name("tts-warmup").start(() -> {
            try {
                if (busy.tryAcquire(5, TimeUnit.SECONDS)) {
                    try {
                        ensureWorker();
                    } finally {
                        busy.release();
                    }
                }
            } catch (Exception e) {
                log.debug("edge-tts warm-up: {}", e.getMessage());
            }
        });
    }

    @PreDestroy
    void stopWorker() {
        if (worker != null) worker.destroyForcibly();
        worker = null;
    }
}
