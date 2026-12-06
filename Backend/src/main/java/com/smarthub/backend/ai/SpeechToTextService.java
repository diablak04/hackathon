package com.smarthub.backend.ai;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Mowa -> tekst przez Whisper (API zgodne z OpenAI: domyslnie Groq whisper-large-v3, darmowy klucz).
 * Web Speech API nie dziala w Android WebView, dlatego rozpoznawanie jest po stronie serwera.
 */

@Service
public class SpeechToTextService {
    private static final Logger log = LoggerFactory.getLogger(SpeechToTextService.class);
    /** Typowe "halucynacje" Whispera przy ciszy - odrzucamy je. */
    private static final List<String> HALLUCINATIONS = List.of(
            "dziękuję za obejrzenie", "dzięki za obejrzenie", "napisy", "subskrybuj", "thank you for watching",
            "do zobaczenia", "amara.org");

    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String baseUrl;
    private final String model;
    private final String apiKey;

    public SpeechToTextService(ObjectMapper json,
                               @Value("${hub.stt.base-url:https://api.groq.com/openai/v1}") String baseUrl,
                               @Value("${hub.stt.model:whisper-large-v3}") String model,
                               @Value("${hub.stt.api-key:}") String apiKey) {
        this.json = json;
        this.baseUrl = baseUrl;
        this.model = model;
        this.apiKey = apiKey;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** WAV (z AudioWavUtils) albo webm/mp4 z MediaRecorder. Zwraca "" przy ciszy. */
    public String transcribe(byte[] audio, String filename, String contentType) throws Exception {
        if (!isConfigured()) throw new IllegalStateException("Brak STT_API_KEY (Whisper) w konfiguracji");
        String boundary = "----hub" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, boundary, "model", model);
        field(body, boundary, "language", "pl");
        field(body, boundary, "response_format", "json");
        field(body, boundary, "temperature", "0");
        field(body, boundary, "prompt",
                "Hej Dom, zgaś światło. Polecenia dla inteligentnego domu: zgaś światło w salonie o 19:00, włącz telewizor za 5 minut, "
                        + "ustaw termostat na 21 stopni, zamknij drzwi.");
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + filename + "\"\r\nContent-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(audio);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/audio/transcriptions"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() >= 300) {
            throw new IllegalStateException("Whisper " + res.statusCode() + ": " + res.body());
        }
        Object textObj = json.readValue(res.body(), Map.class).get("text");
        String text = textObj == null ? "" : textObj.toString().trim();
        String lower = text.toLowerCase(Locale.ROOT);
        if (text.length() < 60 && HALLUCINATIONS.stream().anyMatch(lower::contains)) {
            log.debug("Odrzucono halucynacje Whispera: {}", text);
            return "";
        }
        return text;
    }

    private static void field(ByteArrayOutputStream out, String boundary, String name, String value) {
        out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
