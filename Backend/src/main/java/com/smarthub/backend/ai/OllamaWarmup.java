package com.smarthub.backend.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.smarthub.backend.ai.assistant.AssistantService;
import com.smarthub.backend.ai.assistant.Speaker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Laduje model do pamieci GPU zaraz po starcie backendu (puste /api/generate), zeby pierwsze polecenie
 * nie czekalo ~25 s na wczytanie Qwena z dysku. keep_alive jak w spring.ai.ollama.chat.options.keep-alive.
 */
@Component
public class OllamaWarmup {

    private static final Logger log = LoggerFactory.getLogger(OllamaWarmup.class);

    private final String provider;
    private final String baseUrl;
    private final String model;
    private final String keepAlive;
    private final int numCtx;
    private final ObjectProvider<AssistantService> assistant;

    public OllamaWarmup(@Value("${hub.ai.provider:ollama}") String provider,
                        @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
                        @Value("${spring.ai.ollama.chat.options.model:qwen3:8b}") String model,
                        @Value("${spring.ai.ollama.chat.options.keep-alive:-1m}") String keepAlive,
                        @Value("${spring.ai.ollama.chat.options.num-ctx:8192}") int numCtx,
                        ObjectProvider<AssistantService> assistant) {
        this.assistant = assistant;
        this.numCtx = numCtx;
        this.provider = provider;
        this.baseUrl = baseUrl;
        this.model = model;
        this.keepAlive = keepAlive;
    }

    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        if (!"ollama".equalsIgnoreCase(provider)) return;
        Thread.ofVirtual().name("ollama-warmup").start(() -> {
            long t0 = System.currentTimeMillis();
            try {
                RestClient.create(baseUrl).post().uri("/api/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        // ten sam num_ctx co rozmowy - inaczej Ollama przeladuje model przy pierwszym poleceniu
                        .body(Map.of("model", model, "keep_alive", keepAlive, "options", Map.of("num_ctx", numCtx)))
                        .retrieve().toBodilessEntity();
                log.info("Model {} zaladowany do pamieci w {} ms (keep_alive {})", model, System.currentTimeMillis() - t0, keepAlive);
                // Jedno ciche "czesc" (hub zablokowany = tylko rozmowa, nic sie nie wykona): Ollama przetwarza
                // dlugi prompt systemowy z narzedziami i trzyma go w cache - pierwsze prawdziwe polecenie ~6 s zamiast ~20 s.
                long t1 = System.currentTimeMillis();
                assistant.getObject().handle("cześć", Speaker.LOCKED, "Salon");
                log.info("Prompt systemowy przetworzony w {} ms", System.currentTimeMillis() - t1);
            } catch (Exception e) {
                log.warn("Nie udalo sie wstepnie zaladowac modelu {}: {}", model, e.getMessage());
            }
        });
    }
}
