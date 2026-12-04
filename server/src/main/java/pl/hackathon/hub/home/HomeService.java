package pl.hackathon.hub.home;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import java.io.File;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import pl.hackathon.hub.model.Device;
import pl.hackathon.hub.model.HomeData;
import pl.hackathon.hub.model.LogEntry;
import pl.hackathon.hub.model.Member;
import pl.hackathon.hub.model.Rule;

/** Jedno zrodlo prawdy o domu: stan urzadzen, domownicy, reguly i harmonogram. */
@Service
public class HomeService {
    private static final Logger log = LoggerFactory.getLogger(HomeService.class);
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final DemoClock clock;
    private final EventHub events;
    private final TuyaCloudDriver tuya;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(SerializationFeature.INDENT_OUTPUT);

    @Value("${hub.data-file}")
    private String dataFile;

    private HomeData data = new HomeData();

    public HomeService(DemoClock clock, EventHub events, TuyaCloudDriver tuya) {
        this.clock = clock;
        this.events = events;
        this.tuya = tuya;
    }

    @PostConstruct
    void load() {
        File f = new File(dataFile);
        if (f.exists()) {
            try {
                data = json.readValue(f, HomeData.class);
                log.info("Wczytano stan domu z {}", f.getAbsolutePath());
            } catch (Exception e) {
                log.error("Nie udalo sie wczytac {} - startuje od danych demo", f, e);
                data = seed();
            }
        } else {
            data = seed();
        }
        syncDrivers();
        save();
    }

    // ---------- Odczyt ----------

    public synchronized Map<String, Object> snapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("devices", data.devices);
        s.put("members", data.members.stream().map(m -> Map.of(
                "id", m.id, "name", m.name, "role", m.role, "faceCount", m.faces.size())).toList());
        List<Rule> rules = new ArrayList<>(data.rules);
        rules.sort(Comparator.comparing((Rule r) -> !"active".equals(r.status))
                .thenComparing(r -> r.nextFire == null ? "" : r.nextFire));
        s.put("rules", rules.stream().limit(40).toList());
        List<LogEntry> logCopy = new ArrayList<>(data.log);
        java.util.Collections.reverse(logCopy);
        s.put("log", logCopy.stream().limit(40).toList());
        s.put("clock", Map.of("now", clock.now().toString(), "speed", clock.speed()));
        return s;
    }

    public synchronized List<Device> devices() {
        return List.copyOf(data.devices);
    }

    public synchronized Optional<Member> member(String id) {
        if (id == null) return Optional.empty();
        return data.members.stream().filter(m -> m.id.equals(id)).findFirst();
    }

    /** Wektory twarzy wszystkich domownikow - przegladarka porownuje z nimi twarz z kamery. */
    public synchronized List<Map<String, Object>> faces() {
        return data.members.stream().map(m -> Map.<String, Object>of(
                "memberId", m.id, "name", m.name, "role", m.role, "faces", m.faces)).toList();
    }

    // ---------- Urzadzenia ----------

    /** Zmienia stan urzadzenia. Zwraca blad dla ludzi albo null, gdy sie udalo. */
    public synchronized String setDevice(String deviceId, boolean on, Integer brightness, Member actor, String reason) {
        Device d = data.devices.stream().filter(x -> x.id.equals(deviceId)).findFirst().orElse(null);
        if (d == null) return "Nie znam urządzenia " + deviceId + ".";
        if (d.restricted && actor != null && !actor.isAdult()) {
            return "Tylko dorośli mogą sterować: " + d.name + ".";
        }
        d.on = on;
        if (brightness != null && "light".equals(d.type)) d.brightness = Math.max(1, Math.min(100, brightness));
        addLog("device", d.name + ": " + stateLabel(d) + (reason == null ? "" : " (" + reason + ")"));
        pushToDriver(d);
        changed();
        return null;
    }

    private void pushToDriver(Device d) {
        if (!"tuya".equals(d.driver) || !tuya.isConfigured()) return;
        Device copy = new Device();
        copy.on = d.on;
        copy.brightness = d.brightness;
        CompletableFuture.runAsync(() -> {
            try {
                tuya.apply(copy);
            } catch (Exception e) {
                log.warn("Zarowka Tuya nie odpowiedziala: {}", e.getMessage());
                addLog("system", "Prawdziwa żarówka nie odpowiedziała: " + e.getMessage());
            }
        });
    }

    public static String stateLabel(Device d) {
        return switch (d.type) {
            case "lock" -> d.on ? "zamknięty" : "otwarty";
            case "blinds" -> d.on ? "odsłonięte" : "zasłonięte";
            default -> d.on ? (d.brightness != null ? "włączone (" + d.brightness + "%)" : "włączone") : "wyłączone";
        };
    }

    // ---------- Domownicy ----------

    public synchronized Member addMember(String name, String role) {
        Member m = new Member();
        m.id = UUID.randomUUID().toString().substring(0, 8);
        m.name = name.trim();
        m.role = "dziecko".equals(role) ? "dziecko" : "dorosly";
        data.members.add(m);
        addLog("system", "Nowy domownik: " + m.name);
        changed();
        return m;
    }

    public synchronized boolean addFace(String memberId, List<Double> embedding) {
        Optional<Member> m = member(memberId);
        if (m.isEmpty() || embedding == null || embedding.isEmpty()) return false;
        m.get().faces.add(embedding);
        if (m.get().faces.size() > 10) m.get().faces.remove(0);
        changed();
        events.send("faces", Map.of("memberId", memberId));
        return true;
    }

    public synchronized boolean removeMember(String memberId) {
        boolean removed = data.members.removeIf(m -> m.id.equals(memberId));
        if (removed) {
            changed();
            events.send("faces", Map.of("memberId", memberId));
        }
        return removed;
    }

    // ---------- Reguly ----------

    /** Zapisuje regule i liczy pierwsze wykonanie. Zwraca blad dla ludzi albo null. */
    public synchronized String addRule(Rule rule, Member actor) {
        for (Rule.Action a : rule.actions) {
            Device d = data.devices.stream().filter(x -> x.id.equals(a.deviceId)).findFirst().orElse(null);
            if (d == null) return "Nie znam urządzenia " + a.deviceId + ".";
            if (d.restricted && actor != null && !actor.isAdult()) {
                return "Tylko dorośli mogą ustawiać automatyzacje dla: " + d.name + ".";
            }
        }
        LocalDateTime now = clock.now();
        rule.id = UUID.randomUUID().toString().substring(0, 8);
        rule.createdAt = now.toString();
        rule.status = "active";
        rule.nextFire = firstFire(rule, now).toString();
        data.rules.add(rule);
        addLog("rule", (rule.ownerName != null ? rule.ownerName : "Gość") + " ustawił(a): " + rule.summary);
        changed();
        return null;
    }

    private static LocalDateTime firstFire(Rule rule, LocalDateTime now) {
        if ("in".equals(rule.triggerType)) {
            return now.plusSeconds(Math.max(1, rule.delaySeconds == null ? 1 : rule.delaySeconds));
        }
        LocalTime t = LocalTime.parse(rule.time, HM);
        LocalDateTime candidate = now.toLocalDate().atTime(t);
        return candidate.isAfter(now) ? candidate : candidate.plusDays(1);
    }

    public synchronized boolean cancelRule(String ruleId) {
        for (Rule r : data.rules) {
            if (r.id.equals(ruleId) && "active".equals(r.status)) {
                r.status = "cancelled";
                addLog("rule", "Anulowano: " + r.summary);
                changed();
                return true;
            }
        }
        return false;
    }

    /** Co pol sekundy sprawdzamy, czy jakas regula powinna sie wykonac (w czasie domu). */
    @Scheduled(fixedDelay = 500)
    public synchronized void tick() {
        LocalDateTime now = clock.now();
        for (Rule r : data.rules) {
            if (!"active".equals(r.status) || r.nextFire == null) continue;
            if (LocalDateTime.parse(r.nextFire).isAfter(now)) continue;
            Member owner = member(r.ownerId).orElse(null);
            for (Rule.Action a : r.actions) {
                String err = setDevice(a.deviceId, a.on, a.brightness, owner,
                        "reguła " + (r.ownerName != null ? r.ownerName : "gościa"));
                if (err != null) addLog("system", err);
            }
            r.lastFiredAt = now.toString();
            if ("daily".equals(r.repeat) && "at".equals(r.triggerType)) {
                r.nextFire = LocalDateTime.parse(r.nextFire).plusDays(1).toString();
            } else {
                r.status = "done";
            }
            events.send("rule-fired", Map.of("ruleId", r.id, "summary", r.summary));
            changed();
        }
    }

    // ---------- Pomocnicze ----------

    public synchronized void addLog(String kind, String text) {
        data.log.add(new LogEntry(clock.now().toString(), kind, text));
        if (data.log.size() > 200) data.log.remove(0);
    }

    /** Przywraca dane demo (urzadzenia i reguly). Domownicy z twarzami zostaja. */
    public synchronized void resetDemo() {
        List<Member> keep = data.members;
        data = seed();
        data.members = keep;
        syncDrivers();
        addLog("system", "Reset demo");
        changed();
    }

    public synchronized void changed() {
        save();
        events.send("state", snapshot());
    }

    private void save() {
        try {
            File f = new File(dataFile);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            json.writeValue(f, data);
        } catch (Exception e) {
            log.error("Nie udalo sie zapisac stanu", e);
        }
    }

    /** Jesli skonfigurowano prawdziwa zarowke, podpinamy ja pod lampke w salonie. */
    private void syncDrivers() {
        for (Device d : data.devices) {
            if ("light.lampka".equals(d.id)) d.driver = tuya.isConfigured() ? "tuya" : "sim";
        }
    }

    private static HomeData seed() {
        HomeData h = new HomeData();
        h.devices.add(new Device("light.salon", "light", "Światło w salonie", "salon",
                List.of("światło", "lampa", "salon", "duże światło")));
        h.devices.add(new Device("light.lampka", "light", "Lampka w salonie", "salon",
                List.of("lampka", "żarówka", "mała lampa")));
        h.devices.add(new Device("light.kuchnia", "light", "Światło w kuchni", "kuchnia",
                List.of("kuchnia")));
        h.devices.add(new Device("light.sypialnia", "light", "Światło w sypialni", "sypialnia",
                List.of("sypialnia")));
        h.devices.add(new Device("plug.ekspres", "plug", "Ekspres do kawy", "kuchnia",
                List.of("ekspres", "kawa", "kawę")));
        h.devices.add(new Device("blinds.salon", "blinds", "Rolety w salonie", "salon",
                List.of("rolety", "żaluzje")));
        h.devices.add(new Device("heating.dom", "heating", "Ogrzewanie", "dom",
                List.of("ogrzewanie", "grzanie", "kaloryfery")));
        Device lock = new Device("lock.drzwi", "lock", "Zamek drzwi wejściowych", "przedpokój",
                List.of("drzwi", "zamek"));
        lock.restricted = true;
        lock.on = true;
        h.devices.add(lock);
        h.devices.get(5).on = true; // rolety odsloniete
        return h;
    }
}
