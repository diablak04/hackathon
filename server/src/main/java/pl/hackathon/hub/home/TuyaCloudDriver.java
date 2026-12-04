package pl.hackathon.hub.home;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pl.hackathon.hub.model.Device;

/**
 * Sterowanie prawdziwa zarowka przez Tuya Cloud (zarowki LSC Smart Connect z Action dzialaja w ekosystemie Tuya).
 * Wymaga projektu w Tuya IoT Platform: TUYA_CLIENT_ID, TUYA_CLIENT_SECRET, TUYA_DEVICE_ID w .env.
 * NIETESTOWANE na prawdziwym sprzecie - sprawdzic po zakupie zarowki.
 */
@Component
public class TuyaCloudDriver {
    private static final Logger log = LoggerFactory.getLogger(TuyaCloudDriver.class);
    private static final String EMPTY_BODY_SHA256 =
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Value("${hub.tuya.base-url}") private String baseUrl;
    @Value("${hub.tuya.client-id}") private String clientId;
    @Value("${hub.tuya.client-secret}") private String clientSecret;
    @Value("${hub.tuya.device-id}") private String deviceId;

    private String accessToken;
    private long tokenExpiresAt;

    public boolean isConfigured() {
        return !clientId.isBlank() && !clientSecret.isBlank() && !deviceId.isBlank();
    }

    public void apply(Device device) throws Exception {
        sendCommand(List.of(Map.of("code", "switch_led", "value", device.on)));
        if (device.on && device.brightness != null) {
            int value = Math.max(10, Math.min(1000, device.brightness * 10));
            try {
                sendCommand(List.of(Map.of("code", "bright_value_v2", "value", value)));
            } catch (Exception e) {
                log.warn("Zarowka nie przyjela jasnosci: {}", e.getMessage());
            }
        }
    }

    private void sendCommand(List<Map<String, Object>> commands) throws Exception {
        String path = "/v1.0/iot-03/devices/" + deviceId + "/commands";
        String body = json.writeValueAsString(Map.of("commands", commands));
        JsonNode res = call("POST", path, body, token());
        if (!res.path("success").asBoolean()) {
            throw new IllegalStateException("Tuya: " + res.path("msg").asText(res.toString()));
        }
    }

    private synchronized String token() throws Exception {
        if (accessToken != null && System.currentTimeMillis() < tokenExpiresAt - 60_000) return accessToken;
        JsonNode res = call("GET", "/v1.0/token?grant_type=1", null, null);
        if (!res.path("success").asBoolean()) {
            throw new IllegalStateException("Tuya token: " + res.path("msg").asText(res.toString()));
        }
        accessToken = res.path("result").path("access_token").asText();
        tokenExpiresAt = System.currentTimeMillis() + res.path("result").path("expire_time").asLong(3600) * 1000;
        return accessToken;
    }

    private JsonNode call(String method, String path, String body, String token) throws Exception {
        String t = String.valueOf(System.currentTimeMillis());
        String nonce = UUID.randomUUID().toString();
        String contentHash = body == null ? EMPTY_BODY_SHA256 : sha256(body);
        String stringToSign = method + "\n" + contentHash + "\n\n" + path;
        String toSign = clientId + (token == null ? "" : token) + t + nonce + stringToSign;
        String sign = hmac(toSign).toUpperCase();

        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(8))
                .header("client_id", clientId)
                .header("sign", sign)
                .header("t", t)
                .header("nonce", nonce)
                .header("sign_method", "HMAC-SHA256")
                .header("Content-Type", "application/json");
        if (token != null) req.header("access_token", token);
        req.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return json.readTree(res.body());
    }

    private static String sha256(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(d);
    }

    private String hmac(String s) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(clientSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(s.getBytes(StandardCharsets.UTF_8)));
    }
}
