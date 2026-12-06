package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.ai.home.SmartDevice;
import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.HubGuard;
import com.smarthub.backend.household.Permission;
import com.smarthub.backend.music.RadioService;
import com.smarthub.backend.sensors.SensorService;
import com.smarthub.backend.music.RadioState;
import com.smarthub.backend.music.RadioStation;
import com.smarthub.backend.tasks.TaskDto;
import com.smarthub.backend.tasks.TaskService;
import com.smarthub.backend.tv.TvService;
import com.smarthub.backend.tv.TvState;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Narzedzia, ktorymi model steruje domem. KAZDE sprawdza uprawnienia osob przed hubem
 * ({@link HouseholdService#checkAll}) - model nie moze ich obejsc, nawet gdy "chce".
 * Kontekst wywolania ({@link TurnContext}) zbiera, co AI faktycznie zrobilo i czego odmowiono.
 * Narzedzia wykonawcze maja returnDirect: po ich wywolaniu tura sie konczy (bez drugiego wywolania modelu),
 * a potwierdzenie sklada {@link ReplyTemplates} z tego, co dom zrobil. Listy (listAutomations, listTasks) wracaja do modelu.
 */
@Component
public class AiTools {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger(AiTools.class);

    static final String TURN = "turn";

    private final HomePort home;
    private final AutomationService automations;
    private final HouseholdService household;
    private final RadioService radio;
    private final TvService tv;
    private final TaskService tasks;
    private final SensorService sensors;
    private final org.springframework.beans.factory.ObjectProvider<com.smarthub.backend.weather.WeatherController> weather;

    public AiTools(HomePort home, AutomationService automations, HouseholdService household,
                   RadioService radio, TvService tv, TaskService tasks, SensorService sensors,
                   org.springframework.beans.factory.ObjectProvider<com.smarthub.backend.weather.WeatherController> weather) {
        this.sensors = sensors;
        this.weather = weather;
        this.home = home;
        this.automations = automations;
        this.household = household;
        this.radio = radio;
        this.tv = tv;
        this.tasks = tasks;
    }

    /** Jedna akcja automatyzacji, tak jak widzi ja model. */
    public record ActionParam(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "For lights, tv, thermostat: true = turn on, false = turn off. For the door lock: true = LOCK the door (zamknij), false = UNLOCK / open it (otwórz). Omit to keep.", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats; omit to keep", required = false) Integer value
    ) {
    }

    private static final Pattern ONLY_LIGHTS = Pattern.compile(
            "(świat[łl]|swiat[łl]|lamp|led)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern OTHER_DEVICES = Pattern.compile(
            "(telewiz|tv\\b|termostat|ogrzew|grzej|drzwi|zam(ek|kn)|wszystko)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ONCE = Pattern.compile(
            "(tylko raz|jednorazowo|jeden raz|\braz\b)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern DAILY = Pattern.compile(
            "(codzienn|ka[żz]dego dnia|ka[żz]dy dzie[ńn]|co dzie[ńn]|co rano|co wiecz[oó]r|zawsze o|w ka[żz]dy)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // ------------------------------------------------------------------ dom

    @Tool(returnDirect = true, description = "Immediately controls ONE device (light, thermostat, tv, lock). Use only for commands that should "
            + "happen now. For anything with a time (at 19:00, in 5 minutes, every day) use scheduleAutomation instead. "
            + "Several devices at once (e.g. 'all lights', 'light and tv') = call this tool several times in the SAME response.")
    public String controlDevice(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "For lights, tv, thermostat: true = turn on, false = turn off. For the door lock: true = LOCK the door (zamknij), false = UNLOCK / open it (otwórz). Omit to keep.", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats; omit to keep", required = false) Integer value,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        Optional<SmartDevice> device = home.byId(deviceId);
        if (device.isEmpty()) return "ERROR: unknown deviceId " + deviceId + ". Use ids from the device list.";
        String denied = deny(turn, permissionFor(device.get(), on));
        if (denied != null) return denied;
        // maly model potrafi wywolac to samo dwa razy w jednej odpowiedzi - wykonujemy raz
        boolean repeated = turn.done().stream().anyMatch(d -> "now".equals(d.kind()) && deviceId.equals(d.deviceId())
                && java.util.Objects.equals(on, d.on()) && java.util.Objects.equals(value, d.value()));
        if (repeated) return "OK: already done";
        SmartDevice after = home.apply(deviceId, on, value, turn.actorLabel());
        turn.done().add(new TurnContext.Done("now", deviceId, on, value, null, null));
        return "OK: " + after.name + " is now " + (after.isOn ? "on/locked" : "off/unlocked")
                + (after.value != null ? ", value " + after.value : "");
    }

    @Tool(returnDirect = true, description = "Creates a home automation that the house runs by itself later: at a time (triggerType=at, "
            + "time HH:mm 24h), after a delay (triggerType=in, delaySeconds) or when the measured room temperature crosses "
            + "a threshold (triggerType=temp: 'gdy/jeśli temperatura spadnie poniżej 20' -> tempBelow=20, "
            + "'wzrośnie powyżej 25' / 'będzie cieplej niż 25' -> tempAbove=25). repeat=daily for 'every day', else once. "
            + "One automation may contain several actions. Plain 'światło' (without 'wszystkie') = ONLY the main lamp of the "
            + "room (l1 in Salon); 'wszystkie światła' = every light. Door: 'zamknij' = on:true, 'otwórz' = on:false.")
    public String scheduleAutomation(
            @ToolParam(description = "Short Polish description for the list, imperative, e.g. 'O 19:00 zgaś lampę główną'") String summary,
            @ToolParam(description = "at | in") String triggerType,
            @ToolParam(description = "HH:mm (24h) when triggerType=at", required = false) String time,
            @ToolParam(description = "Seconds when triggerType=in", required = false) Integer delaySeconds,
            @ToolParam(description = "triggerType=temp: fire when temperature drops BELOW this (°C)", required = false) Double tempBelow,
            @ToolParam(description = "triggerType=temp: fire when temperature rises ABOVE this (°C)", required = false) Double tempAbove,
            @ToolParam(description = "once | daily", required = false) String repeat,
            @ToolParam(description = "What to do when it fires") List<ActionParam> actions,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.MANAGE_AUTOMATIONS);
        if (denied != null) return denied;

        Automation a = new Automation();
        a.summary = summary;
        a.triggerType = triggerType;
        a.time = time;
        a.delaySeconds = delaySeconds;
        if (tempBelow != null || tempAbove != null) {
            a.triggerType = "temp";
            a.tempOp = tempBelow != null ? "below" : "above";
            a.tempValue = tempBelow != null ? tempBelow : tempAbove;
        }
        // Maly model potrafi ustawic "daily" bez powodu - powtarzanie tylko, gdy uzytkownik je wypowiedzial.
        a.repeat = "daily".equalsIgnoreCase(repeat) && DAILY.matcher(turn.command()).find() ? "daily" : "once";
        // temperatura: domyslnie za kazdym razem (jak termostat), raz - tylko gdy ktos tak powie
        if ("temp".equals(a.triggerType)) a.repeat = ONCE.matcher(turn.command()).find() ? "once" : "always";
        a.command = turn.command();
        a.source = turn.source();
        a.ownerName = turn.userName();
        a.ownerId = turn.memberId();
        a.actions = new ArrayList<>();
        if (actions != null) {
            for (ActionParam p : actions) a.actions.add(new Automation.Action(p.deviceId(), p.on(), p.value()));
        }
        // "zgaś światło" dotyczy tylko oświetlenia - maly model potrafi dorzucic telewizor czy termostat.
        if (ONLY_LIGHTS.matcher(turn.command()).find() && !OTHER_DEVICES.matcher(turn.command()).find()) {
            a.actions.removeIf(x -> home.byId(x.deviceId()).map(d -> !d.isLight()).orElse(false));
        }
        // Zaplanowac mozna tylko to, czym wolno sterowac (dziecko nie zaplanuje otwarcia drzwi).
        for (Automation.Action act : a.actions) {
            Optional<SmartDevice> d = home.byId(act.deviceId());
            if (d.isPresent()) {
                String no = deny(turn, permissionFor(d.get(), act.on()));
                if (no != null) return no;
            }
        }
        // to samo zaplanowane drugi raz w tej samej turze (powtorzone wywolanie) - pomijamy
        boolean repeated = turn.done().stream().anyMatch(d -> "automation".equals(d.kind())
                && automations.active().stream().anyMatch(x -> x.id.equals(d.automationId())
                && java.util.Objects.equals(x.triggerType, a.triggerType)
                && java.util.Objects.equals(x.time, AutomationService.normalizeTimeOrNull(a.time))
                && java.util.Objects.equals(x.delaySeconds, a.delaySeconds)
                && x.actions.equals(a.actions)));
        if (repeated) return "OK: already scheduled";
        String error = automations.create(a);
        if (error != null) return "ERROR: " + error;
        turn.done().add(new TurnContext.Done("automation", null, null, null, a.id, a.summary));
        // juz teraz jest ponizej/powyzej progu -> dziala od razu, bez czekania na nastepny odczyt ESP32
        if ("temp".equals(a.triggerType)) automations.onSensors(new SensorService.SensorsUpdatedEvent(sensors.all()));
        return "OK: automation " + a.id + " scheduled" + (a.nextFire != null ? ", first run " + a.nextFire : "");
    }

    @Tool(description = "Lists active home automations (id | description | next run | repeat).")
    public List<String> listAutomations() {
        return automations.active().stream()
                .map(a -> a.id + " | " + a.summary + " | next: " + (a.nextFire != null ? a.nextFire : "przy zmianie temperatury") + " | " + a.repeat)
                .toList();
    }

    @Tool(returnDirect = true, description = "Cancels an active automation by id (get ids from listAutomations).")
    public String cancelAutomation(@ToolParam(description = "Automation id") String id, ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.MANAGE_AUTOMATIONS);
        if (denied != null) return denied;
        boolean ok = automations.cancel(id);
        if (ok) turn.done().add(new TurnContext.Done("cancel", null, null, null, id, null));
        return ok ? "OK: cancelled " + id : "ERROR: no active automation " + id;
    }

    // ------------------------------------------------------------------ muzyka i TV (moduly music/ i tv/)

    @Tool(returnDirect = true, description = "Plays radio music. YOU choose the station that best fits the request from the "
            + "station list in [Kontekst] by matching the request to the station's style: sleep/relax/calm/quiet -> ambient or drone "
            + "(Deszczowy wieczór); focus/study/work -> lofi; morning/energy/good mood -> Zimny poranek; Christmas/festive/holiday -> "
            + "Grudzień i Święta ONLY when the person asks for it. No details ('włącz muzykę'): evening/night -> calm ambient, "
            + "otherwise lofi. Pass its stationId. Use mood only when no station fits.")
    public String playRadio(
            @ToolParam(description = "Station id from the station list, e.g. cur-rainy-1", required = false) String stationId,
            @ToolParam(description = "Fallback mood: morning, rainy, christmas, lofi", required = false) String mood,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.PLAY_MUSIC);
        if (denied != null) return denied;
        log.info("AI playRadio: stationId={}, mood={}", stationId, mood);
        RadioState state = radio.play(pickStation(stationId, mood).id(), null, null, null);
        String name = state.currentStation() != null ? state.currentStation().name() : String.valueOf(mood);
        turn.done().add(new TurnContext.Done("media", null, true, null, null, "Radio: " + name));
        return "OK: playing " + name;
    }

    @Tool(returnDirect = true, description = "Stops radio music.")
    public String stopRadio(ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, null);
        if (denied != null) return denied;
        radio.stop();
        turn.done().add(new TurnContext.Done("media", null, false, null, null, "Radio zatrzymane"));
        return "OK: radio stopped";
    }

    @Tool(returnDirect = true, description = "Turns on live TV. YOU choose the channel that best fits the request from the "
            + "TV channel list in [Kontekst] (news -> Wiadomości, cartoons/for a child -> Dla dzieci, music videos -> Muzyka, "
            + "a movie -> Filmy; Polish channels first unless English is asked for) and pass its channelId. "
            + "'włącz telewizję' with no details: keep the current channel (omit channelId).")
    public String watchTv(@ToolParam(description = "Channel id from the TV channel list, e.g. 4fun-kids", required = false) String channelOrCategory,
                          ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.WATCH_TV);
        if (denied != null) return denied;
        TvState state = tv.watch(channelOrCategory);
        String name = state.currentChannel() != null ? state.currentChannel().name() : channelOrCategory;
        turn.done().add(new TurnContext.Done("media", null, true, null, null, "TV: " + name));
        return "OK: watching " + name;
    }

    @Tool(returnDirect = true, description = "Stops live TV.")
    public String stopTv(ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, null);
        if (denied != null) return denied;
        tv.stop();
        turn.done().add(new TurnContext.Done("media", null, false, null, null, "TV zatrzymana"));
        return "OK: TV stopped";
    }

    @Tool(returnDirect = true, description = "Changes radio/music volume. Use 'volume' for an exact level 0-100, or 'change' "
            + "for relative: 'głośniej' = +15, 'ciszej'/'ścisz' = -15, 'dużo głośniej' = +30.")
    public String setRadioVolume(
            @ToolParam(description = "Exact volume 0-100", required = false) Integer volume,
            @ToolParam(description = "Relative change, e.g. 15 or -15", required = false) Integer change,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.PLAY_MUSIC);
        if (denied != null) return denied;
        int current = radio.getState().volume();
        int next = volume != null ? volume : current + (change != null ? change : 0);
        RadioState s = radio.setVolume(next);
        turn.done().add(new TurnContext.Done("media", null, null, s.volume(), null, "Głośność muzyki: " + s.volume() + "%"));
        return "OK: radio volume " + s.volume();
    }

    @Tool(returnDirect = true, description = "Switches radio to the next (or previous) station of the current mood.")
    public String nextRadioStation(
            @ToolParam(description = "true = previous station instead of next", required = false) Boolean previous,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.PLAY_MUSIC);
        if (denied != null) return denied;
        RadioState st = radio.getState();
        List<RadioStation> list = radio.getStations(st.activeMood() == null ? "all" : st.activeMood());
        if (list.isEmpty()) return "ERROR: no stations";
        int i = 0;
        for (int k = 0; k < list.size(); k++) {
            if (st.currentStation() != null && list.get(k).id().equals(st.currentStation().id())) i = k;
        }
        int n = Math.floorMod(i + (Boolean.TRUE.equals(previous) ? -1 : 1), list.size());
        RadioStation next = list.get(n);
        radio.play(next.id(), next.mood(), null, null);
        turn.done().add(new TurnContext.Done("media", null, true, null, null, "Radio: " + next.name()));
        return "OK: playing " + next.name();
    }

    @Tool(returnDirect = true, description = "TV sound: mute/unmute ('wycisz telewizor') or set TV volume (exact 0-100 or relative change).")
    public String setTvAudio(
            @ToolParam(description = "true = mute, false = unmute", required = false) Boolean muted,
            @ToolParam(description = "Exact volume 0-100", required = false) Integer volume,
            @ToolParam(description = "Relative change, e.g. 15 or -15", required = false) Integer change,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.WATCH_TV);
        if (denied != null) return denied;
        Integer next = volume != null ? volume : change != null ? tv.getState().volume() + change : null;
        if (next != null) next = Math.max(0, Math.min(100, next));
        TvState s = tv.updateAudio(next, muted);
        String summary = s.muted() ? "Telewizor wyciszony" : "Głośność telewizora: " + s.volume() + "%";
        turn.done().add(new TurnContext.Done("media", null, null, s.volume(), null, summary));
        return "OK: " + summary;
    }

    /** Ekrany strony huba (zakladki w pasku bocznym) + tryb pasywny. */
    static final List<String> SCREENS = List.of("home", "music", "tv", "tasks", "ambient");

    @Tool(returnDirect = true, description = "Opens / shows a screen of the hub app ('pokaż ...', 'otwórz ...', 'przejdź do ...'): home (ekran główny), music (muzyka/radio), "
            + "tv (telewizja), tasks (zadania), ambient (tryb pasywny / nocny, przygaszony ekran).")
    public String showScreen(@ToolParam(description = "home | music | tv | tasks | ambient") String screen, ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, null);
        if (denied != null) return denied;
        String s = screen == null ? "" : screen.trim().toLowerCase();
        if (!SCREENS.contains(s)) return "ERROR: unknown screen, use one of " + SCREENS;
        String label = switch (s) {
            case "music" -> "Otwieram muzykę";
            case "tv" -> "Otwieram telewizję";
            case "tasks" -> "Otwieram zadania";
            case "ambient" -> "Włączam tryb pasywny";
            default -> "Wracam na ekran główny";
        };
        // front przelacza ekran po kind=screen (deviceId = nazwa ekranu)
        turn.done().add(new TurnContext.Done("screen", s, null, null, null, label));
        return "OK: " + label;
    }

    /** Prawdziwe czujniki (ESP32) do [Kontekst]. */
    /** Pogoda na zewnatrz (Open-Meteo, pamietana 10 min) - do pytan "jaka pogoda", "czy wziac kurtke". */
    String describeWeather() {
        var w = weather.getIfAvailable();
        if (w == null) return "brak danych";
        var now = w.current();
        if (!now.available()) return "brak danych";
        return "%s, %s°C (%s)".formatted(now.condition(), now.outdoorTemp(), now.place());
    }

    String describeSensors() {
        return sensors.describe();
    }

    /**
     * Zawsze stacja z katalogu aplikacji: po id, a gdy model poda tylko opis ("good mood", "deszczowy wieczór")
     * - po nastroju, nazwie i stylu. Nic nie pasuje -> pierwsza stacja lo-fi.
     */
    RadioStation pickStation(String stationId, String mood) {
        List<RadioStation> catalog = radio.catalog();
        String id = stationId == null ? "" : stationId.trim();
        for (RadioStation s : catalog) if (s.id().equalsIgnoreCase(id)) return s;
        String q = ((mood == null ? "" : mood) + " " + id).toLowerCase().trim();
        RadioStation best = null;
        int bestScore = 0;
        for (RadioStation s : catalog) {
            String hay = (s.mood() + " " + s.moodLabel() + " " + s.name() + " " + s.tags()).toLowerCase();
            int score = 0;
            for (String word : q.split("[^\\p{L}0-9]+")) if (word.length() > 2 && hay.contains(word)) score++;
            if (score > bestScore) { bestScore = score; best = s; }
        }
        if (best != null) return best;
        return catalog.stream().filter(s -> s.mood().equals("lofi")).findFirst().orElse(catalog.getFirst());
    }

    /** Katalog z aplikacji do [Kontekst]: model wybiera stacje / kanal po id. */
    String describeCatalog() {
        StringBuilder sb = new StringBuilder("Stacje radia (id | nazwa | nastrój | styl):");
        radio.catalog().forEach(s -> sb.append("\n- ").append(s.id()).append(" | ").append(s.name())
                .append(" | ").append(s.moodLabel()).append(" | ").append(s.tags()));
        sb.append("\nKanały TV (id | nazwa | kategoria | język):");
        tv.getChannels(null).forEach(c -> sb.append("\n- ").append(c.id()).append(" | ").append(c.name())
                .append(" | ").append(c.category()).append(" | ").append(c.country()));
        return sb.toString();
    }

    /** Stan muzyki i TV do [Kontekst] - "co leci", "glosniej" (wzgledem obecnej glosnosci). */

    String describeMedia() {
        RadioState r = radio.getState();
        TvState t = tv.getState();
        String radioLine = r.playing() && r.currentStation() != null
                ? "gra " + r.currentStation().name() + " (nastrój " + r.activeMood() + ", głośność " + r.volume() + "%)"
                : "wyłączone (głośność " + r.volume() + "%)";
        String tvLine = t.playing() && t.currentChannel() != null
                ? "kanał " + t.currentChannel().name() + (t.muted() ? ", wyciszony" : ", głośność " + t.volume() + "%")
                : "wyłączony";
        return "Radio: " + radioLine + ". Telewizja: " + tvLine + ".";
    }

    // ------------------------------------------------------------------ zadania (modul tasks/)

    @Tool(returnDirect = true, description = "Adds a household task for today. owner = who should do it (person's name) or 'Wszyscy'; "
            + "omit owner for the speaking person's own task.")
    public String addTask(
            @ToolParam(description = "Task description") String title,
            @ToolParam(description = "Person name or 'Wszyscy'; omit = the speaker", required = false) String owner,
            @ToolParam(description = "Time label, e.g. Rano, Do 18:00, Wieczór", required = false) String timeLabel,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        boolean own = owner == null || owner.isBlank() || owner.equalsIgnoreCase(turn.userName());
        String denied = deny(turn, own ? Permission.OWN_TASKS : Permission.ASSIGN_TASKS);
        if (denied != null) return denied;
        TaskDto t = tasks.addTask(title, own ? turn.userName() : owner, timeLabel);
        turn.done().add(new TurnContext.Done("task", null, null, null, null, "Zadanie: " + t.title() + " (" + t.owner() + ")"));
        return "OK: task added for " + t.owner();
    }

    @Tool(returnDirect = true, description = "Marks a pending task as done by part of its title.")
    public String completeTask(@ToolParam(description = "Part of task title") String titleQuery, ToolContext toolContext) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, Permission.OWN_TASKS);
        if (denied != null) return denied;
        return tasks.completeByQuery(titleQuery).map(t -> {
            turn.done().add(new TurnContext.Done("task", null, true, null, null, "Zrobione: " + t.title()));
            return "OK: completed " + t.title();
        }).orElse("ERROR: no matching open task");
    }

    @Tool(description = "Lists household tasks for today (title | who | when | done) - ONLY to answer a question like "
            + "'jakie mam zadania?'. To SHOW / OPEN the tasks screen ('pokaż zadania', 'otwórz zadania') use showScreen.")
    public List<String> listTasks() {
        return tasks.getAllTasks().stream()
                .map(t -> t.title() + " | " + t.owner() + " | " + t.time() + " | " + (t.done() ? "done" : "open"))
                .toList();
    }

    // ------------------------------------------------------------------ preferencje mowiacego (member_preferences)

    @Tool(returnDirect = true, description = "Remembers a personal preference of the SPEAKING person for later commands like "
            + "'zrób mi ciepło' or 'moje światło'. Use only when the person asks to remember / says what they like. "
            + "Keys: temperatura (Celsius), jasnosc (light %), radio (mood: morning, rainy, christmas, lofi), kanal (TV channel); "
            + "other short key if needed.")
    public String rememberPreference(
            @ToolParam(description = "Preference key, e.g. temperatura, jasnosc, radio, kanal") String key,
            @ToolParam(description = "Value, e.g. 21, 40, lofi") String value,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        String denied = deny(turn, null);
        if (denied != null) return denied;
        if (turn.memberId() == null || "GUEST".equals(turn.role())) {
            turn.denied().add("Preferencje zapamiętuję tylko domownikom rozpoznanym po twarzy.");
            return "DENIED: guests have no saved preferences.";
        }
        String k = prefKey(key);
        String v = value == null ? "" : value.trim();
        if (k.isEmpty() || v.isEmpty()) return "ERROR: key and value are required";
        household.setPreference(turn.memberId(), turn.memberId(), k, v);
        turn.done().add(new TurnContext.Done("pref", null, null, null, null, "Zapamiętam: " + prefLabel(k, v)));
        return "OK: remembered " + k + "=" + v;
    }

    /** Domyslne wartosci "jak lubie", gdy osoba nic nie zapamietala. */
    static final Map<String, String> PREF_DEFAULTS = Map.of("temperatura", "22", "jasnosc", "70", "radio", "lofi");

    /** Zapisane preferencje mowiacego (bez domyslnych), np. "jasnosc=40, temperatura=21"; "brak" gdy nic. */
    String describePreferences(TurnContext turn) {
        Map<String, String> p = savedPreferences(turn);
        return p.isEmpty() ? "brak" : String.join(", ", p.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
    }

    /** Do [Kontekst]: zapisane wartosci + domyslne dla brakujacych (z dopiskiem), zeby model nie zgadywal. */
    String effectivePreferences(TurnContext turn) {
        Map<String, String> saved = savedPreferences(turn);
        java.util.TreeMap<String, String> out = new java.util.TreeMap<>();
        PREF_DEFAULTS.forEach((k, v) -> out.put(k, v + " (domyślna)"));
        out.putAll(saved);
        return String.join(", ", out.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
    }

    private Map<String, String> savedPreferences(TurnContext turn) {
        if (turn.memberId() == null || "GUEST".equals(turn.role())) return Map.of();
        try {
            return household.getPreferences(turn.memberId());
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    /** "Temperatura" / "jasność światła" -> "temperatura" / "jasnosc_swiatla" (klucz w bazie: a-z0-9_.). */
    static String prefKey(String key) {
        if (key == null) return "";
        String k = java.text.Normalizer.normalize(key.trim().toLowerCase().replace('ł', 'l'), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9_.]+", "_")
                .replaceAll("^_+|_+$", "");
        return k.length() > 60 ? k.substring(0, 60) : k;
    }

    private static String prefLabel(String k, String v) {
        return switch (k) {
            case "temperatura" -> "lubisz " + v + "°C";
            case "jasnosc" -> "lubisz światło na " + v + "%";
            case "radio" -> "Twoje radio to " + v;
            case "kanal" -> "Twój kanał to " + v;
            default -> k.replace('_', ' ') + " = " + v;
        };
    }

    // ------------------------------------------------------------------ uprawnienia

    /** Zamek = CONTROL_LOCKS; wlaczenie telewizora = WATCH_TV (zeby limit godzin nie dal sie obejsc); reszta = CONTROL_DEVICES. */
    static Permission permissionFor(SmartDevice d, Boolean on) {
        return HubGuard.forDevice(d.type, !Boolean.FALSE.equals(on));
    }

    /** null = wolno; inaczej komunikat dla modelu (i wpis w turn.denied z powodem po polsku). */
    private String deny(TurnContext turn, Permission p) {
        AccessDecision d = check(turn, p);
        if (d.allowed()) return null;
        turn.denied().add(d.reason());
        if (p != null && p.isGrantable() && !turn.locked() && !turn.approvable().contains(p.name())) turn.approvable().add(p.name());
        return "DENIED: " + d.reason() + " Explain this kindly to the person in Polish and do not try other tools for it.";
    }

    /** p == null = wystarczy, ze hub jest odblokowany. */
    AccessDecision check(TurnContext turn, Permission p) {
        if (turn.locked()) return new AccessDecision(false, "Hub jest zablokowany – najpierw spójrz w kamerę.");
        return p == null ? new AccessDecision(true, "ok") : household.checkAll(turn.present(), p);
    }

    static TurnContext turn(ToolContext ctx) {
        Object t = ctx == null ? null : ctx.getContext().get(TURN);
        return t instanceof TurnContext tc ? tc : TurnContext.anonymous("");
    }
}
