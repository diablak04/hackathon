package com.smarthub.backend.automation;

import com.smarthub.backend.sensors.SensorService;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.ai.home.SmartDevice;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Harmonogram automatyzacji. Co pol sekundy sprawdza (wg HubClock), czy cos jest do wykonania.
 * Kazda zmiana od razu w bazie (tabela automations); lista w pamieci to tylko szybki podglad dla tick().
 */
@Service
public class AutomationService {
    private static final Logger log = LoggerFactory.getLogger(AutomationService.class);
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final HomePort smartHome;
    private final HubClock clock;
    private final AutomationRepository repo;
    private final List<Automation> automations = new CopyOnWriteArrayList<>();
    private final List<Consumer<Automation>> firedListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();

    /** Jednorazowa automatyzacja spozniona o wiecej niz tyle (backend byl wylaczony) -> "missed", bez wykonania. */
    static final long MISSED_AFTER_MINUTES = 5;

    public AutomationService(HomePort home, HubClock clock, AutomationRepository repo) {
        this.smartHome = home;
        this.clock = clock;
        this.repo = repo;
        load();
    }

    /** Wczytanie po starcie. Zalegle: codzienne -> nastepny termin, jednorazowe (mocno spoznione) -> missed. */
    synchronized void load() {
        automations.clear();
        LocalDateTime now = clock.now();
        List<Automation> saved;
        try {
            saved = repo.loadRecent(10);
        } catch (org.springframework.dao.DataAccessException e) {
            // np. profil testowy bez migracji Flyway - startujemy z pusta lista zamiast wywracac aplikacje
            log.warn("Nie wczytano automatyzacji z bazy: {}", e.getMostSpecificCause().getMessage());
            return;
        }
        for (Automation a : saved) {
            if ("active".equals(a.status) && a.nextFire != null
                    && a.nextFire.isBefore(now.minusMinutes(MISSED_AFTER_MINUTES))) {
                if ("daily".equals(a.repeat)) {
                    while (!a.nextFire.isAfter(now)) a.nextFire = a.nextFire.plusDays(1);
                } else {
                    a.status = "missed";
                    log.warn("Automatyzacja {} ({}) nie wykonana - backend byl wylaczony o {}", a.id, a.summary, a.nextFire);
                }
                repo.updateState(a);
            }
            automations.add(a);
        }
        log.info("Wczytano automatyzacje: {} aktywnych", active().size());
    }

    public void onFired(Consumer<Automation> l) {
        firedListeners.add(l);
    }

    public void onChange(Runnable l) {
        changeListeners.add(l);
    }

    /**
     * Tworzy automatyzacje. Zwraca komunikat bledu dla czlowieka albo null, gdy sie udalo.
     * time "HH:mm" dla at; delaySeconds dla in.
     */
    public String create(Automation a) {
        // Uprawnienia (kto moze planowac, czy dziecko moze sterowac zamkiem) sprawdza wolajacy przez HouseholdService.
        if (a.actions == null || a.actions.isEmpty()) return "Nie wiem, co mam zrobić.";
        for (Automation.Action act : a.actions) {
            Optional<SmartDevice> d = smartHome.byId(act.deviceId());
            if (d.isEmpty()) return "Nie znam urządzenia " + act.deviceId() + ".";
        }
        LocalDateTime now = clock.now();
        switch (a.triggerType == null ? "" : a.triggerType) {
            case "at" -> {
                LocalTime t;
                try {
                    t = LocalTime.parse(normalizeTime(a.time), HM);
                } catch (Exception e) {
                    return "Nie zrozumiałem godziny. Powiedz np. „o 19:00”.";
                }
                a.time = t.format(HM);
                LocalDateTime first = now.toLocalDate().atTime(t);
                a.nextFire = first.isAfter(now) ? first : first.plusDays(1);
            }
            case "in" -> {
                if (a.delaySeconds == null || a.delaySeconds <= 0) return "Nie zrozumiałem, za ile czasu.";
                a.nextFire = now.plusSeconds(a.delaySeconds);
            }
            case "temp" -> {
                if (!"below".equals(a.tempOp) && !"above".equals(a.tempOp)) return "Nie zrozumiałem, czy chodzi o spadek, czy wzrost temperatury.";
                if (a.tempValue == null || a.tempValue < -20 || a.tempValue > 50) return "Nie zrozumiałem progu temperatury.";
                a.time = null;
                a.delaySeconds = null;
                a.nextFire = null;
                if (a.tempRoom != null && a.tempRoom.isBlank()) a.tempRoom = null;
            }
            default -> {
                return "Nie zrozumiałem, kiedy to zrobić.";
            }
        }
        a.id = UUID.randomUUID().toString().substring(0, 8);
        a.status = "active";
        a.createdAt = now;
        if ("temp".equals(a.triggerType)) {
            if (!"once".equals(a.repeat)) a.repeat = "always";
        } else if (!"daily".equals(a.repeat)) {
            a.repeat = "once";
        }
        if (a.summary == null || a.summary.isBlank()) a.summary = describe(a);
        repo.insert(a);
        automations.add(a);
        log.info("Nowa automatyzacja {}: {} (pierwsze wykonanie {})", a.id, a.summary, a.nextFire);
        changed();
        return null;
    }

    /** Reset demo. */
    public void clear() {
        repo.deleteAll();
        automations.clear();
        changed();
    }

    public boolean cancel(String id) {
        for (Automation a : automations) {
            if (a.id.equals(id) && "active".equals(a.status)) {
                a.status = "cancelled";
                repo.updateState(a);
                changed();
                return true;
            }
        }
        return false;
    }

    /** Aktywne najpierw (wg czasu), potem kilka ostatnich wykonanych/anulowanych. */
    public List<Automation> list() {
        List<Automation> active = automations.stream().filter(a -> "active".equals(a.status))
                .sorted(Comparator.comparing((Automation a) -> a.nextFire, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        List<Automation> rest = automations.stream().filter(a -> !"active".equals(a.status))
                .sorted(Comparator.comparing((Automation a) -> a.lastFiredAt != null ? a.lastFiredAt : a.createdAt).reversed())
                .limit(10).toList();
        List<Automation> out = new ArrayList<>(active);
        out.addAll(rest);
        return out;
    }

    public List<Automation> active() {
        return automations.stream().filter(a -> "active".equals(a.status)).toList();
    }

    @Scheduled(fixedDelay = 500)
    public void tick() {
        LocalDateTime now = clock.now();
        for (Automation a : automations) {
            if (!"active".equals(a.status) || a.nextFire == null || a.nextFire.isAfter(now)) continue;
            fire(a, now);
        }
    }

    /** Ponowne uzbrojenie "always" dopiero, gdy temperatura wroci o tyle za prog (bez wlacz/wylacz co odczyt). */
    static final double HYSTERESIS = 0.5;
    /** Automatyzacje temp, ktore juz zadzialaly i czekaja, az temperatura wroci (tylko w pamieci). */
    private final java.util.Set<String> waitingForReset = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Nowy odczyt z czujnika -> automatyzacje "gdy temperatura spadnie ponizej / wzrosnie powyzej". */
    @org.springframework.context.event.EventListener
    public void onSensors(SensorService.SensorsUpdatedEvent event) {
        LocalDateTime now = clock.now();
        for (Automation a : automations) {
            if (!"active".equals(a.status) || !"temp".equals(a.triggerType) || a.tempValue == null) continue;
            Optional<SensorService.Reading> r = SensorService.pick(event.readings(), a.tempRoom);
            if (r.isEmpty()) continue;
            double t = r.get().temperature();
            boolean below = "below".equals(a.tempOp);
            boolean crossed = below ? t < a.tempValue : t > a.tempValue;
            boolean reset = below ? t >= a.tempValue + HYSTERESIS : t <= a.tempValue - HYSTERESIS;
            if (waitingForReset.contains(a.id)) {
                if (reset) waitingForReset.remove(a.id);
                continue;
            }
            if (crossed) {
                log.info("Czujnik {} ({}°C) -> automatyzacja {}", r.get().room(), t, a.id);
                fire(a, now);
                if ("active".equals(a.status)) waitingForReset.add(a.id);
            }
        }
    }

    private synchronized void fire(Automation a, LocalDateTime now) {
        if (!"active".equals(a.status)) return;
        for (Automation.Action act : a.actions) {
            smartHome.apply(act.deviceId(), act.on(), act.value(), "automatyzacja " + a.id);
        }
        a.lastFiredAt = now;
        if ("daily".equals(a.repeat) && a.nextFire != null) {
            while (!a.nextFire.isAfter(now)) a.nextFire = a.nextFire.plusDays(1);
        } else if (!"always".equals(a.repeat)) {
            a.status = "done";
        }
        repo.updateState(a);
        log.info("Wykonano automatyzacje {}: {}", a.id, a.summary);
        firedListeners.forEach(l -> l.accept(a));
        changed();
    }

    /** Po przestawieniu zegara demo przelicz godziny "at" wzgledem nowego czasu. */
    public void reschedule() {
        LocalDateTime now = clock.now();
        for (Automation a : automations) {
            if (!"active".equals(a.status) || !"at".equals(a.triggerType)) continue;
            LocalDateTime first = now.toLocalDate().atTime(LocalTime.parse(a.time, HM));
            a.nextFire = first.isAfter(now) ? first : first.plusDays(1);
            repo.updateState(a);
        }
        changed();
    }

    private void changed() {
        changeListeners.forEach(Runnable::run);
    }

    /** Jak normalizeTime, ale null dla braku godziny (do porownan). */
    public static String normalizeTimeOrNull(String t) {
        return t == null ? null : normalizeTime(t);
    }

    /** "19" -> "19:00", "7.30" -> "07:30" */
    static String normalizeTime(String t) {
        if (t == null) return "";
        String s = t.trim().replace('.', ':');
        if (s.matches("\\d{1,2}")) s = s + ":00";
        if (s.matches("\\d:\\d{2}")) s = "0" + s;
        return s;
    }

    private String describe(Automation a) {
        StringBuilder sb = new StringBuilder();
        if ("temp".equals(a.triggerType)) {
            sb.append("always".equals(a.repeat) ? "Zawsze gdy" : "Gdy")
                    .append(" temperatura").append(a.tempRoom != null ? " (" + a.tempRoom + ")" : "")
                    .append("below".equals(a.tempOp) ? " spadnie poniżej " : " wzrośnie powyżej ")
                    .append(SensorService.fmt(a.tempValue)).append("°C");
        } else {
            sb.append("at".equals(a.triggerType)
                    ? ("daily".equals(a.repeat) ? "Codziennie o " : "O ") + a.time
                    : "Za " + a.delaySeconds + " s");
        }
        sb.append(": ");
        List<String> parts = new ArrayList<>();
        for (Automation.Action act : a.actions) {
            SmartDevice d = smartHome.byId(act.deviceId()).orElse(null);
            String name = d == null ? act.deviceId() : d.name + " (" + d.room + ")";
            String what = act.value() != null ? "ustaw na " + act.value() + (d != null && d.isHeating() ? "°C" : "%")
                    : Boolean.TRUE.equals(act.on()) ? ("lock".equals(d == null ? "" : d.type) ? "zamknij" : "włącz")
                    : ("lock".equals(d == null ? "" : d.type) ? "otwórz" : "wyłącz");
            parts.add(what + " " + name);
        }
        sb.append(String.join(", ", parts));
        return sb.toString();
    }
}
