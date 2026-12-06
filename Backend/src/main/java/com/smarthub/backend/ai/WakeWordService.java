package com.smarthub.backend.ai;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleConsumer;

/**
 * Slowo wybudzajace przez openWakeWord (lokalnie na serwerze, bez chmury). Tablet wysyla ciagly dzwiek
 * (PCM 16 kHz) przez /ws/wake, staly proces Pythona (wake/oww_worker.py) liczy model dla kazdego tabletu osobno
 * i zglasza wykrycie. Dopiero wtedy tablet wysyla polecenie do Whispera - zwykle rozmowy w pokoju nie wychodza.
 * Gdy openWakeWord nie dziala (brak pakietu) -> available()=false, tablet wraca do "Hej Dom" przez Whispera.
 */
@Service
public class WakeWordService {

    private static final Logger log = LoggerFactory.getLogger(WakeWordService.class);

    private final String engine;
    private final String python;
    private final String model;
    private final String label;
    private final double threshold;
    private final Map<String, DoubleConsumer> listeners = new ConcurrentHashMap<>();

    private volatile Process worker;
    private volatile Writer in;
    private volatile boolean ready;
    private long retryAfter;

    public WakeWordService(@Value("${hub.wake.engine:openwakeword}") String engine,
                           @Value("${hub.wake.python:${hub.tts.python:python}}") String python,
                           @Value("${hub.wake.model:hey_jarvis}") String model,
                           @Value("${hub.wake.label:Hey Jarvis}") String label,
                           @Value("${hub.wake.threshold:0.25}") double threshold) {
        this.engine = engine;
        this.python = python;
        this.model = model;
        this.label = label;
        this.threshold = threshold;
    }

    /** Slowo do pokazania na ekranie, np. "Hey Jarvis". */
    public String label() {
        return label;
    }

    public boolean enabled() {
        return "openwakeword".equalsIgnoreCase(engine);
    }

    public synchronized boolean available() {
        if (!enabled()) return false;
        if (ready && worker != null && worker.isAlive()) return true;
        return ensureWorker();
    }

    public void open(String streamId, DoubleConsumer onWake) {
        listeners.put(streamId, onWake);
        send("S " + streamId);
    }

    /** Fragment dzwieku: PCM 16-bit little-endian, 16 kHz, mono (dowolna dlugosc - worker sklada ramki 80 ms). */
    /** false = proces padl (strumien przepadl) - tablet powinien polaczyc sie od nowa. */
    public boolean feed(String streamId, byte[] pcm) {
        if (!ready) return false;
        if (pcm.length == 0 || !listeners.containsKey(streamId)) return true;
        send("F " + streamId + " " + Base64.getEncoder().encodeToString(pcm));
        return ready;
    }

    public void close(String streamId) {
        if (listeners.remove(streamId) != null) send("E " + streamId);
    }

    private synchronized void send(String line) {
        if (!ready || in == null) return;
        try {
            in.write(line + "\n");
            in.flush();
        } catch (Exception e) {
            log.warn("openWakeWord: {}", e.getMessage());
            stopWorker();
        }
    }

    private synchronized boolean ensureWorker() {
        if (System.currentTimeMillis() < retryAfter) return false;
        try {
            Path script = Files.createTempFile("hub-oww-", ".py");
            try (InputStream s = getClass().getResourceAsStream("/wake/oww_worker.py")) {
                if (s == null) return false;
                Files.copy(s, script, StandardCopyOption.REPLACE_EXISTING);
            }
            script.toFile().deleteOnExit();
            ProcessBuilder pb = new ProcessBuilder(python, "-u", script.toString(), model, String.valueOf(threshold));
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            String first = out.readLine();
            if (first == null || !first.startsWith("R ")) {
                log.warn("openWakeWord nie wystartowal (pip install openwakeword onnxruntime?) - tablet uzyje \"Hej Dom\" przez Whispera");
                p.destroyForcibly();
                retryAfter = System.currentTimeMillis() + 60_000;
                return false;
            }
            worker = p;
            in = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
            ready = true;
            Thread.ofVirtual().name("oww-reader").start(() -> read(p, out));
            log.info("Slowo wybudzajace: openWakeWord gotowy ({}, prog {})", label, threshold);
            return true;
        } catch (Exception e) {
            log.warn("openWakeWord niedostepny: {}", e.getMessage());
            retryAfter = System.currentTimeMillis() + 60_000;
            return false;
        }
    }

    private void read(Process p, BufferedReader out) {
        try {
            String line;
            while ((line = out.readLine()) != null) {
                if (line.startsWith("W ")) {
                    String[] w = line.split(" ");
                    DoubleConsumer l = listeners.get(w[1]);
                    if (l != null) l.accept(Double.parseDouble(w[2]));
                } else if (line.startsWith("L ")) {
                    String[] l = line.split(" ");
                    if (Integer.parseInt(l[3]) > 150 || Double.parseDouble(l[2]) > 0.02) {
                        log.info("Nasluch {}: najwyzszy wynik {} (prog {}), glosnosc {}", l[1].substring(0, Math.min(6, l[1].length())), l[2], threshold, l[3]);
                    }
                } else if (line.startsWith("X ")) {
                    log.debug("openWakeWord: {}", line.substring(2));
                }
            }
        } catch (Exception e) {
            log.debug("openWakeWord reader: {}", e.getMessage());
        } finally {
            synchronized (this) {
                if (worker == p) {
                    ready = false;
                    worker = null;
                    // strumienie trzeba otworzyc od nowa - tablety polacza sie ponownie
                }
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        if (enabled()) Thread.ofVirtual().name("oww-warmup").start(this::available);
    }

    @PreDestroy
    synchronized void stopWorker() {
        ready = false;
        if (worker != null) worker.destroyForcibly();
        worker = null;
    }
}
