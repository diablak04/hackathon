package pl.hackathon.hub.model;

import java.util.ArrayList;
import java.util.List;

/** Automatyzacja utworzona z polecenia glosowego, np. "o 19 zgas swiatlo". */
public class Rule {
    public String id;
    public String ownerId;
    public String ownerName;
    /** Oryginalne polecenie domownika. */
    public String command;
    /** Opis dla ludzi, np. "O 19:00 zgasze swiatlo w salonie". */
    public String summary;
    /** at = o godzinie, in = za X sekund */
    public String triggerType;
    /** HH:mm dla triggerType=at */
    public String time;
    /** Liczba sekund dla triggerType=in */
    public Integer delaySeconds;
    /** once albo daily */
    public String repeat = "once";
    public List<Action> actions = new ArrayList<>();
    /** active, done, cancelled */
    public String status = "active";
    /** Nastepne wykonanie w czasie domu (ISO LocalDateTime). */
    public String nextFire;
    public String createdAt;
    public String lastFiredAt;

    public static class Action {
        public String deviceId;
        public boolean on;
        /** 1-100 albo null, gdy nie zmieniamy jasnosci. */
        public Integer brightness;

        public Action() {}

        public Action(String deviceId, boolean on, Integer brightness) {
            this.deviceId = deviceId;
            this.on = on;
            this.brightness = brightness;
        }
    }
}
