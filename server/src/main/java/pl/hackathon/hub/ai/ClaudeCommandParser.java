package pl.hackathon.hub.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.BadRequestException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import pl.hackathon.hub.model.Device;
import pl.hackathon.hub.model.Member;

/** Zamienia polecenie w jezyku naturalnym na automatyzacje (JSON zgodny ze schematem) przez Claude API. */
@Component
public class ClaudeCommandParser {
    private static final Logger log = LoggerFactory.getLogger(ClaudeCommandParser.class);
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.forLanguageTag("pl"));

    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final AnthropicClient client;
    private final boolean enabled;

    @Value("${hub.ai.model}") private String model;
    @Value("${hub.ai.fallbacks}") private boolean fallbacks;

    public ClaudeCommandParser(Environment env) {
        String key = env.getProperty("ANTHROPIC_API_KEY", "");
        AnthropicClient c = null;
        try {
            AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().fromEnv()
                    .timeout(Duration.ofSeconds(25))
                    .maxRetries(1);
            if (!key.isBlank()) b.apiKey(key);
            c = b.build();
        } catch (Exception e) {
            log.warn("Brak danych logowania do Claude ({}) - polecenia obsluzy parser zapasowy", e.getMessage());
        }
        this.client = c;
        this.enabled = c != null && !"false".equalsIgnoreCase(env.getProperty("HUB_AI_ENABLED", "true"));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public ParsedCommand parse(String text, Member member, List<Device> devices, LocalDateTime now) throws Exception {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(systemPrompt(member, devices, now))
                .addUserMessage(text)
                .outputConfig(OutputConfig.builder()
                        .effort(OutputConfig.Effort.LOW)
                        .format(JsonOutputFormat.builder().schema(schema(devices)).build())
                        .build());
        Message response;
        if (fallbacks) {
            try {
                response = client.messages().create(params.build().toBuilder()
                        .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                        .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                        .build());
            } catch (BadRequestException e) {
                log.warn("Fallbacks odrzucone ({}), ponawiam bez nich", e.getMessage());
                response = client.messages().create(params.build());
            }
        } else {
            response = client.messages().create(params.build());
        }

        String stop = response.stopReason().map(Object::toString).orElse("");
        if ("refusal".equals(stop)) throw new IllegalStateException("Model odmowil");
        String body = response.content().stream()
                .flatMap(b -> b.text().stream())
                .map(t -> t.text())
                .collect(Collectors.joining());
        return json.readValue(body, ParsedCommand.class);
    }

    private static String systemPrompt(Member member, List<Device> devices, LocalDateTime now) {
        String who = member == null
                ? "Nierozpoznana osoba (gość)."
                : member.name + " (" + (member.isAdult() ? "dorosły" : "dziecko") + ").";
        String deviceList = devices.stream()
                .map(d -> "- " + d.id + ": " + d.name + " (pokój: " + d.room + ", typ: " + d.type
                        + ", inne nazwy: " + String.join(", ", d.aliases)
                        + (d.restricted ? ", tylko dla dorosłych" : "")
                        + ", teraz: " + (d.on ? "włączone" : "wyłączone")
                        + (d.brightness != null && "light".equals(d.type) ? " " + d.brightness + "%" : "")
                        + (d.temperature != null ? " " + d.temperature + "°C" : "") + ")")
                .collect(Collectors.joining("\n"));
        return """
                Jesteś asystentem inteligentnego domu wbudowanym w hub na tablecie. Zamieniasz polecenie \
                domownika (po polsku, często z rozpoznawania mowy, więc z możliwymi literówkami) na automatyzację.

                Teraz w domu jest: %s.
                Mówi: %s

                Urządzenia:
                %s

                Znaczenie pola "on" zależy od typu: light/plug/tv/heating/thermostat = włączone, blinds = odsłonięte, lock = zamknięte.

                Zasady:
                - triggerType "now", gdy polecenie ma się wykonać od razu; "at", gdy podano godzinę \
                (time w formacie HH:mm, 24h); "in", gdy podano odstęp ("za 5 minut" -> delaySeconds 300).
                - Godzina bez pory dnia oznacza najbliższe jej wystąpienie; "wieczorem o 7" to 19:00.
                - repeat "daily" tylko przy "codziennie", "każdego dnia" itp., inaczej "once".
                - Gdy nie wskazano pokoju, a pasuje kilka świateł, wybierz światło w salonie. \n                Przy kilku termostatach bez pokoju ustaw wszystkie.
                - "Wszystkie światła" = wszystkie urządzenia typu light.
                - brightness 1-100 tylko gdy podano jasność (tylko light), inaczej -1.
                - temperature 5-30 (°C) tylko gdy podano temperaturę (tylko heating/thermostat), inaczej -1. \n                "Zrób cieplej" bez liczby = obecna temperatura + 2.
                - Dziecko nie może sterować urządzeniami "tylko dla dorosłych": wtedy understood=false \
                i grzecznie wyjaśnij w reply.
                - Jeśli polecenie nie dotyczy urządzeń albo jest niejasne: understood=false, actions puste, \
                a reply to krótkie pytanie doprecyzowujące.
                - reply: jedno krótkie zdanie po polsku do tej osoby, po imieniu jeśli je znasz, \
                np. "Jasne, Janie, o 19:00 zgaszę światło w salonie."
                - summary: krótki opis automatyzacji na listę, bez zwracania się do osoby, \
                np. "O 19:00 zgaś światło w salonie" albo "Codziennie o 7:00 odsłoń rolety".
                """.formatted(WHEN.format(now), who, deviceList);
    }

    private static JsonOutputFormat.Schema schema(List<Device> devices) {
        List<String> ids = devices.stream().map(d -> d.id).toList();
        Map<String, Object> action = Map.of(
                "type", "object",
                "additionalProperties", false,
                "required", List.of("deviceId", "on", "brightness", "temperature"),
                "properties", Map.of(
                        "deviceId", Map.of("type", "string", "enum", ids),
                        "on", Map.of("type", "boolean"),
                        "brightness", Map.of("type", "integer"),
                        "temperature", Map.of("type", "integer")));
        Map<String, Object> props = Map.of(
                "understood", Map.of("type", "boolean"),
                "reply", Map.of("type", "string"),
                "summary", Map.of("type", "string"),
                "triggerType", Map.of("type", "string", "enum", List.of("now", "at", "in")),
                "time", Map.of("type", "string"),
                "delaySeconds", Map.of("type", "integer"),
                "repeat", Map.of("type", "string", "enum", List.of("once", "daily")),
                "actions", Map.of("type", "array", "items", action));
        return JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .putAdditionalProperty("required", JsonValue.from(List.of(
                        "understood", "reply", "summary", "triggerType", "time", "delaySeconds", "repeat", "actions")))
                .putAdditionalProperty("properties", JsonValue.from(props))
                .build();
    }
}
