package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.ai.home.HomeDescriber;
import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.Permission;
import com.smarthub.backend.ai.home.SmartDevice;
import com.smarthub.backend.ai.SpeechToTextService;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Mozg huba: polecenie domownika -> model jezykowy z narzedziami (lokalny Qwen / Claude) -> dom wykonuje.
 * Kto mowi i co mu wolno - z biletu Face ID (X-Hub-Session); kazde narzedzie sprawdza uprawnienia w bazie.
 * Gdy modelu brak albo zawiedzie - parser zapasowy, zeby dom zawsze reagowal.
 */
@Service
public class AssistantService {
    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.forLanguageTag("pl"));

    /** Wynik tury: co uslyszano, co odpowiedziano i co dom faktycznie zrobil. */
    public record Reply(boolean ok, String text, String reply, String source, String model,
                        List<TurnContext.Done> done, List<String> denied, String error,
                        /** Na co rodzic moze dac zgode PIN-em (front pokazuje klawiature i ponawia polecenie). */
                        List<String> approvable) {
        public Reply(boolean ok, String text, String reply, String source, String model,
                     List<TurnContext.Done> done, List<String> denied, String error) {
            this(ok, text, reply, source, model, done, denied, error, List.of());
        }
    }

    private final HomePort home;
    private final AutomationService automations;
    private final HubClock clock;
    private final AiTools tools;
    private final SpeechToTextService stt;
    private final ChatClient chat;
    private final String modelName;
    private final boolean noThink;
    private volatile String lastModelError;

    public AssistantService(HomePort home, AutomationService automations, HubClock clock, AiTools tools,
                            SpeechToTextService stt, Map<String, ChatModel> chatModels,
                            @Value("${hub.ai.provider:}") String provider,
                            @Value("${spring.ai.anthropic.api-key:}") String anthropicKey,
                            @Value("${spring.ai.openai.api-key:}") String openAiKey,
                            @Value("${spring.ai.ollama.chat.options.model:}") String ollamaModel) {
        this.home = home;
        this.automations = automations;
        this.clock = clock;
        this.tools = tools;
        this.stt = stt;
        // ollama = lokalny Qwen (domyslnie), claude / openai = chmura, none = sam parser zapasowy
        String p = provider == null ? "" : provider.trim().toLowerCase(Locale.ROOT);
        String wanted = switch (p) {
            case "ollama", "qwen", "local" -> "ollamaChatModel";
            case "claude", "anthropic" -> hasKey(anthropicKey) ? "anthropicChatModel" : null;
            case "openai" -> hasKey(openAiKey) ? "openAiChatModel" : null;
            case "none", "" -> null;
            default -> p; // pelna nazwa beana, np. ollamaChatModel
        };
        ChatModel model = wanted == null ? null : chatModels.get(wanted);
        this.modelName = model == null ? null : wanted;
        // tryb myslenia maja modele Qwen3 - wylaczamy go (patrz nizej)
        this.noThink = "ollamaChatModel".equals(wanted) && ollamaModel.startsWith("qwen3");
        if (model == null) {
            log.warn("Model AI niedostepny (HUB_AI_PROVIDER={}, brak klucza?) - polecenia obsluzy parser zapasowy", provider);
            this.chat = null;
        } else {
            log.info("Model AI: {}", wanted);
            ChatClient.Builder builder = ChatClient.builder(model);
            // Pamiec rozmowy trzyma tylko tekst odpowiedzi (bez wywolan narzedzi). Maly lokalny model
            // widzi w niej "Jasne, zapalilem" i zaczyna tylko odpisywac zamiast wywolac narzedzie - wiec u niego wylaczona.
            if (!"ollamaChatModel".equals(wanted)) {
                ChatMemory memory = MessageWindowChatMemory.builder().maxMessages(12).build();
                builder.defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build());
            }
            // Qwen3 domyslnie "mysli" setki tokenow przed kazda odpowiedzia - na hubie liczy sie czas reakcji.
            if (noThink) builder.defaultOptions(OllamaChatOptions.builder().disableThinking());
            this.chat = builder.build();
        }
    }

    private static boolean hasKey(String k) {
        return k != null && !k.isBlank() && !k.startsWith("demo");
    }

    public Map<String, Object> status() {
        return Map.of(
                "model", modelName == null ? "brak (parser zapasowy)" : modelName,
                "modelError", lastModelError == null ? "" : lastModelError,
                "stt", stt.isConfigured());
    }

    // ------------------------------------------------------------------

    /** Polecenie glosowe: nagranie (webm/mp4/wav) -> Whisper -> handle(). */
    public Reply handleVoice(byte[] audio, String filename, String contentType, Long durationMs,
                             Speaker who, String room) {
        if (durationMs != null && durationMs < 500) {
            return failed("", "Za krótko. Przytrzymaj przycisk i powiedz polecenie.");
        }
        String text;
        try {
            text = stt.transcribe(audio, filename == null ? "nagranie.webm" : filename,
                    contentType == null ? "audio/webm" : contentType);
        } catch (Exception e) {
            return failed("", "Nie udało się rozpoznać mowy: " + e.getMessage());
        }
        if (text.isBlank()) return failed("", "Nic nie usłyszałem. Spróbuj jeszcze raz.");
        return handle(text, who, room);
    }

    /** Wypowiedz bez "Hej Dom" - zwykla rozmowa w pokoju, AI jej nie dostaje. */
    public static final String WAKE_IGNORED = "wake-ignored";
    /** Samo "Hej Dom" - front czeka na polecenie (nastepna wypowiedz bez slowa wybudzajacego). */
    public static final String WAKE_ONLY = "wake-only";

    /**
     * Nasluch "Hej Dom": kazda wypowiedz z pokoju -> Whisper; do AI idzie tylko to, co zaczyna sie od "Hej Dom".
     * "Hej Dom, zgas swiatlo" = jedno nagranie; "Hej Dom" ... "zgas swiatlo" = front wysle polecenie osobno (wake=false).
     */
    public Reply handleWake(byte[] audio, String filename, String contentType, Speaker who, String room) {
        String text;
        try {
            text = stt.transcribe(audio, filename == null ? "nagranie.wav" : filename,
                    contentType == null ? "audio/wav" : contentType);
        } catch (Exception e) {
            return new Reply(false, "", "", WAKE_IGNORED, null, List.of(), List.of(), e.getMessage());
        }
        Optional<String> command = WakePhrase.strip(text);
        if (command.isEmpty()) return new Reply(false, text, "", WAKE_IGNORED, null, List.of(), List.of(), null);
        if (command.get().isBlank()) {
            String name = who == null || who.name() == null ? "" : ", " + who.name();
            return new Reply(true, text, "Słucham" + name + "?", WAKE_ONLY, null, List.of(), List.of(), null);
        }
        return handle(command.get(), who, room);
    }

    /**
     * Slowo wybudzajace wykryl juz openWakeWord na serwerze (tablet wysyla nagranie dopiero po wykryciu):
     * "Hey Jarvis, zgas swiatlo" -> "Zgas swiatlo"; samo "Hey Jarvis" -> "Slucham?".
     */
    public Reply handleDetected(byte[] audio, String filename, String contentType, Speaker who, String room) {
        String text;
        try {
            text = stt.transcribe(audio, filename == null ? "nagranie.wav" : filename,
                    contentType == null ? "audio/wav" : contentType);
        } catch (Exception e) {
            return failed("", "Nie rozpoznano mowy: " + e.getMessage());
        }
        String command = WakePhrase.stripDetected(text);
        if (command.isBlank() || command.replaceAll("[\\p{Punct}\\s]", "").isEmpty()) {
            String name = who == null || who.name() == null ? "" : ", " + who.name();
            return new Reply(true, text, "Słucham" + name + "?", WAKE_ONLY, null, List.of(), List.of(), null);
        }
        return handle(command, who, room);
    }

    /** Polecenie tekstem (albo z rozpoznawania mowy). */
    /** Ta sama wypowiedz od tej samej osoby w tym czasie = jedno polecenie (dwie karty / dwa tablety w pokoju). */
    static final long DUPLICATE_MS = 5000;
    public static final String DUPLICATE = "duplicate";

    private record InFlight(long at, java.util.concurrent.CompletableFuture<Reply> reply) {
    }

    private final Map<String, InFlight> recent = new java.util.concurrent.ConcurrentHashMap<>();

    public Reply handle(String text, Speaker who, String room) {
        if (text == null || text.isBlank()) return failed("", "Puste polecenie.");
        String key = (who == null || who.memberId() == null ? "-" : who.memberId()) + "|" + WakePhrase.normalize(text);
        long now = System.currentTimeMillis();
        recent.values().removeIf(f -> now - f.at() > DUPLICATE_MS);
        var mine = new java.util.concurrent.CompletableFuture<Reply>();
        InFlight prev = recent.putIfAbsent(key, new InFlight(now, mine));
        if (prev != null) {
            try {
                Reply first = prev.reply().get(90, java.util.concurrent.TimeUnit.SECONDS);
                // odmowe wolno powtorzyc (np. po PIN-ie rodzica); wykonane polecenie - nie drugi raz
                if (first.denied().isEmpty()) {
                    return new Reply(first.ok(), first.text(), first.reply(), DUPLICATE, first.model(),
                            first.done(), first.denied(), null, first.approvable());
                }
            } catch (Exception e) {
                log.debug("Poprzednie takie samo polecenie nie skonczylo sie: {}", e.getMessage());
            }
            recent.put(key, new InFlight(now, mine));
        }
        try {
            Reply r = execute(text, who, room);
            mine.complete(r);
            return r;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        }
    }

    /** Reset demo/eval - kolejne takie samo polecenie wykona sie normalnie. */
    public void forgetRecent() {
        recent.clear();
    }

    private Reply execute(String text, Speaker who, String room) {
        TurnContext turn = TurnContext.of(who, room, text.trim(), "llm");

        if (chat != null) {
            try {
                String reply = ask(turn, turn.command());
                lastModelError = null;
                // Model odpowiedzial, ale niczego nie wykonal, a polecenie jest jednoznaczne -> wykonaj parserem.
                if (turn.done().isEmpty() && turn.denied().isEmpty()) {
                    FallbackCommandParser.Result fb = FallbackCommandParser.parse(turn.command(), turn.userName(), home.devices());
                    if (fb.understood()) {
                        log.warn("Model nie wywolal narzedzia dla '{}' - wykonuje parser zapasowy", turn.command());
                        return runFallback(turn.withSource("llm+fallback"), fb);
                    }
                    // Parser nie rozumie, a model twierdzi, ze cos zrobil -> jedna ponowna proba z przypomnieniem.
                    if (CLAIMS_ACTION.matcher(reply == null ? "" : reply).find()) {
                        log.warn("Model twierdzi, ze wykonal '{}', ale nie wywolal narzedzia - ponawiam", turn.command());
                        reply = ask(turn, turn.command() + "\n\n(Nie wywołałeś żadnego narzędzia, więc nic się nie stało. "
                                + "Wywołaj teraz odpowiednie narzędzie.)");
                        if (turn.done().isEmpty() && turn.denied().isEmpty()) {
                            reply = "Nie udało mi się tego wykonać. Spróbuj powiedzieć inaczej, np. „ustaw termostat w sypialni na 22 stopnie”.";
                        }
                    }
                }
                // Cos zrobiono albo odmowiono -> potwierdzenie z faktow (model nie byl wolany drugi raz).
                if (!turn.done().isEmpty() || !turn.denied().isEmpty()) reply = ReplyTemplates.build(turn, home);
                return new Reply(turn.denied().isEmpty(), turn.command(), clean(reply), "llm", modelName,
                        List.copyOf(turn.done()), List.copyOf(turn.denied()), null, List.copyOf(turn.approvable()));
            } catch (Exception e) {
                lastModelError = e.getMessage();
                log.warn("Model AI zawiodl ({}), uzywam parsera zapasowego", e.toString());
            }
        }
        TurnContext fbTurn = turn.withSource("fallback");
        return runFallback(fbTurn, FallbackCommandParser.parse(turn.command(), turn.userName(), home.devices()));
    }

    /** Twierdzenia typu "ustawilem / zostal wlaczony / anulowalem" - podejrzane, gdy nie bylo wywolania narzedzia. */
    private static final java.util.regex.Pattern CLAIMS_ACTION = java.util.regex.Pattern.compile(
            "(zosta[łl]|[łl]em\\b|anulowa[łl]|zaplanowa[łl]|w[łl][aą]czon|wy[łl][aą]czon|zgaszon|zapalon|ustawion|zamkni[eę]t|otwart)",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    private String ask(TurnContext turn, String userText) {
        return chat.prompt()
                .system(SYSTEM_PROMPT)
                .user(userMessage(turn, userText))
                .tools(tools)
                .toolContext(Map.of(AiTools.TURN, turn))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID,
                        turn.userName() == null ? "gosc-" + turn.room() : turn.userName()))
                .call()
                .content();
    }

    private Reply runFallback(TurnContext turn, FallbackCommandParser.Result r) {
        if (!r.understood()) {
            return new Reply(false, turn.command(), r.reply(), turn.source(), null, List.of(), List.of(), null);
        }
        // Te same uprawnienia co w narzedziach modelu - parser zapasowy nie jest furtka.
        List<Permission> needed = new ArrayList<>();
        if (!"now".equals(r.triggerType())) needed.add(Permission.MANAGE_AUTOMATIONS);
        for (Automation.Action a : r.actions()) {
            home.byId(a.deviceId()).map(d -> AiTools.permissionFor(d, a.on())).ifPresent(needed::add);
        }
        for (Permission p : needed) {
            AccessDecision d = tools.check(turn, p);
            if (!d.allowed()) {
                return new Reply(false, turn.command(), d.reason(), turn.source(), null, List.of(), List.of(d.reason()), null,
                        p.isGrantable() && !turn.locked() ? List.of(p.name()) : List.of());
            }
        }
        if ("now".equals(r.triggerType())) {
            for (Automation.Action a : r.actions()) {
                home.apply(a.deviceId(), a.on(), a.value(), turn.actorLabel());
                turn.done().add(new TurnContext.Done("now", a.deviceId(), a.on(), a.value(), null, null));
            }
        } else {
            Automation a = new Automation();
            a.summary = r.summary();
            a.command = turn.command();
            a.ownerName = turn.userName();
            a.ownerId = turn.memberId();
            a.triggerType = r.triggerType();
            a.time = r.time();
            a.delaySeconds = r.delaySeconds();
            a.repeat = r.repeat();
            a.actions = new ArrayList<>(r.actions());
            a.source = turn.source();
            String error = automations.create(a);
            if (error != null) return new Reply(false, turn.command(), error, turn.source(), null, List.of(), List.of(), null);
            turn.done().add(new TurnContext.Done("automation", null, null, null, a.id, a.summary));
        }
        return new Reply(true, turn.command(), r.reply(), turn.source(), null,
                List.copyOf(turn.done()), List.of(), null);
    }

    private static Reply failed(String text, String msg) {
        return new Reply(false, text, msg, "none", null, List.of(), List.of(), msg);
    }

    /** Odpowiedz jest czytana na glos - bez Markdown. */
    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[*`#_~]", "").trim();
    }

    private static String roleLabel(String role) {
        if (role == null) return "domownik";
        return switch (role) {
            case "OWNER" -> "właściciel";
            case "ADMIN" -> "rodzic";
            case "USER" -> "dorosły";
            case "CHILD" -> "dziecko";
            case "GUEST" -> "gość";
            default -> "domownik";
        };
    }

    /**
     * STALE zasady - ten sam tekst przy kazdym poleceniu, wiec Ollama trzyma go (razem z opisami narzedzi)
     * w pamieci podrecznej i nie przelicza od nowa. Wszystko, co sie zmienia, idzie w {@link #userMessage}.
     */
    static final String SYSTEM_PROMPT = """
            Jesteś asystentem inteligentnego domu na tablecie (hub domowy). Mówisz po polsku, krótko             (1-2 zdania, zwykły tekst bez Markdown, bo odpowiedź jest czytana na głos).
            Każda wiadomość zawiera [Kontekst] (czas, kto mówi, urządzenia i ich stan) oraz [Polecenie].

            Zasady:
            - Polecenie dotyczące domu MUSISZ wykonać narzędziem - samo napisanie, że coś zrobisz, niczego nie zmienia.
            - Zmieniaj WYŁĄCZNIE to, o co osoba prosi. Nie ruszaj innych urządzeń (termostatów, taśmy LED,             telewizora), nawet jeśli są w tym samym pokoju.
            - Nie ustawiaj jasności ani temperatury, jeśli osoba jej nie podała. "Cieplej" / "zimniej" = obecna             temperatura tego termostatu plus / minus 2 stopnie.
            - Polecenie "na teraz" -> controlDevice, jedno wywołanie na urządzenie. Kilka urządzeń = kilka wywołań             w TEJ SAMEJ odpowiedzi. Nie powtarzaj tego samego wywołania.
            - Polecenie z czasem ("o 19", "za 10 minut", "codziennie o 7") -> JEDNO wywołanie scheduleAutomation             (kilka urządzeń = kilka akcji w tej jednej automatyzacji). Nie wykonuj od razu tego, co ma być później.
            - Temperatura w domu: "ile jest stopni", "jak ciepło w domu", "jaka temperatura w salonie" -> odpowiedz             z linii "Czujniki" w [Kontekst], bez narzędzi (to pomiar, a nie nastawa termostatu). Brak czujnika -> powiedz,             że nie masz pomiaru. "Gdy/jeśli temperatura spadnie poniżej 20 włącz ogrzewanie" -> scheduleAutomation             z tempBelow=20 (powyżej -> tempAbove), bez time i delaySeconds.
            - "Za X minut/godzin" -> triggerType=in z delaySeconds (pół godziny = 1800). NIE przeliczaj tego             na godzinę zegarową. triggerType=at tylko dla konkretnej godziny ("o 19", "o 7 rano").
            - "Wieczorem o 8" = 20:00, "rano o 7" = 07:00. Godzina bez pory dnia = najbliższe jej wystąpienie.
            - Samo "światło" (bez "wszystkie") = JEDNO urządzenie: lampa główna w pokoju tabletu, chyba że osoba             wskaże inny pokój. "Wszystkie światła" = każde urządzenie typu light. Telewizor i termostat nie są światłem.
            - repeat=daily TYLKO gdy osoba powiedziała "codziennie", "każdego dnia" itp. Inaczej once.
            - Zamek: "zamknij" = on:true, "otwórz" = on:false.
            - Telewizja na żywo / kanał ("włącz bajki", "wiadomości") -> watchTv; muzyka / radio -> playRadio;             zadania domowe -> addTask / listTasks / completeTask.
            - "Anuluj ..." / "nie gaś jednak ..." -> od razu cancelAutomation z id z listy aktywnych automatyzacji             w [Kontekst] (pasującej do opisu osoby).
            - Uprawnienia sprawdzają narzędzia - nie odmawiaj sam z siebie, tylko wywołaj narzędzie.
            - Nigdy nie pisz, że coś zrobiłeś, jeśli nie wywołałeś narzędzia.
            - Powitanie, luźna rozmowa ("jak się masz", "dzięki") albo pytanie spoza domu: odpowiedz krótko             i naturalnie po polsku, BEZ narzędzi i bez wspominania o urządzeniach. Zwracaj się do osoby po imieniu.
            - Jeśli polecenie jest niejasne, zadaj jedno krótkie pytanie.
            - Muzyka: "ścisz/ciszej/głośniej" -> setRadioVolume (gdy gra radio; gdy gra telewizja i nie ma radia -> setTvAudio),             "następna/inna stacja" -> nextRadioStation, "wycisz telewizor" -> setTvAudio muted=true.             "Co leci?" -> odpowiedz z linii Media w [Kontekst], bez narzędzi.
            - "Pokaż/otwórz zadania/muzykę/telewizję", "wróć na ekran główny", "tryb nocny/pasywny" -> showScreen             (otwiera ekran). Tylko pytanie "jakie mam zadania?" / "co mam dziś do zrobienia?" -> listTasks.
            - Preferencje: "zapamiętaj, że lubię 21 stopni" / "lubię radio lofi" -> rememberPreference (temperatura,             jasnosc, radio, kanal) i NIC więcej. "Zrób mi ciepło", "jak lubię", "moje światło", "moja muzyka" ->             użyj wartości z "Preferencje mówiącego" w [Kontekst] (to liczy się jako podana wartość): ciepło = termostat             w pokoju tabletu na DOKŁADNIE wartość temperatura z "Preferencje mówiącego" (także gdy jest "domyślna"),             światło = lampa główna na wartość jasnosc, muzyka = playRadio z nastrojem radio.
            """;

    /** Zmienna czesc: czas, kto mowi, stan urzadzen + samo polecenie. */
    String userMessage(TurnContext turn, String command) {
        String who = turn.locked() ? "nikt nie jest rozpoznany (hub zablokowany - możesz tylko rozmawiać)"
                : turn.userName() == null ? "gość"
                : turn.userName() + " (" + roleLabel(turn.role()) + ")"
                + (turn.present().size() > 1 ? "; przy hubie jest więcej osób (" + turn.present().size() + ")" : "");
        return """
                [Kontekst]
                Teraz: %s. Tablet stoi w pokoju: %s. Mówi: %s.
                Urządzenia (id: nazwa, pokój, typ, stan):
                %s
                Aktywne automatyzacje (id | opis | kiedy):
                %s
                Preferencje mówiącego: %s
                Media: %s
                Czujniki (zmierzona temperatura): %s

                [Polecenie]
                %s""".formatted(WHEN.format(clock.now()), turn.room(), who, HomeDescriber.describe(home.devices()),
                activeAutomations(), tools.effectivePreferences(turn), tools.describeMedia(), tools.describeSensors(), command);
    }

    private String activeAutomations() {
        List<String> lines = automations.active().stream()
                .map(a -> "- " + a.id + " | " + a.summary + " | " + (a.nextFire != null ? a.nextFire.toLocalTime().withNano(0) : "przy zmianie temperatury")
                        + ("daily".equals(a.repeat) ? " codziennie" : ""))
                .toList();
        return lines.isEmpty() ? "- brak" : String.join("\n", lines);
    }
}
