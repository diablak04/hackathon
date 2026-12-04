package pl.hackathon.hub.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Zamiana mowy na tekst przez Whisper (API zgodne z OpenAI: Groq albo OpenAI). */
@Service
public class SttService {
    /** Typowe "halucynacje" Whispera przy ciszy - odrzucamy je. */
    private static final List<String> HALLUCINATIONS = List.of(
            "dziękuję za obejrzenie", "dzięki za obejrzenie", "napisy", "subskrybuj", "thank you for watching",
            "do zobaczenia", "amara.org");

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Value("${hub.stt.base-url}") private String baseUrl;
    @Value("${hub.stt.model}") private String model;
    @Value("${hub.stt.api-key}") private String apiKey;

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public String transcribe(byte[] audio, String filename, String contentType) throws Exception {
        if (!isConfigured()) throw new IllegalStateException("Brak STT_API_KEY w .env");
        String boundary = "----hub" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, boundary, "model", model);
        field(body, boundary, "language", "pl");
        field(body, boundary, "response_format", "json");
        field(body, boundary, "temperature", "0");
        field(body, boundary, "prompt",
                "Polecenia dla inteligentnego domu: zgaś światło w salonie o 19:00, włącz ekspres za 5 minut, zamknij drzwi.");
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + (filename == null ? "nagranie.webm" : filename) + "\"\r\nContent-Type: "
                + (contentType == null ? "audio/webm" : contentType) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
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
        String text = json.readTree(res.body()).path("text").asText("").trim();
        String lower = text.toLowerCase(Locale.ROOT);
        if (HALLUCINATIONS.stream().anyMatch(lower::contains) && text.length() < 60) return "";
        return text;
    }

    private static void field(ByteArrayOutputStream out, String boundary, String name, String value) {
        out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
