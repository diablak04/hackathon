package pl.hackathon.hub.ai;

import java.util.ArrayList;
import java.util.List;

/** Polecenie domownika zamienione na automatyzacje. Ten sam ksztalt zwraca Claude (JSON) i parser zapasowy. */
public class ParsedCommand {
    /** false = nie zrozumiano polecenia, reply zawiera pytanie doprecyzowujace. */
    public boolean understood;
    /** Krotka odpowiedz huba po polsku. */
    public String reply;
    /** Opis automatyzacji bez zwracania sie do osoby, np. "O 19:00 zgas swiatlo w salonie". */
    public String summary = "";
    /** now = od razu, at = o godzinie, in = za X sekund */
    public String triggerType = "now";
    /** HH:mm dla at, inaczej pusty */
    public String time = "";
    /** Sekundy dla in, inaczej 0 */
    public int delaySeconds;
    /** once albo daily */
    public String repeat = "once";
    public List<Act> actions = new ArrayList<>();

    public static class Act {
        public String deviceId;
        public boolean on;
        /** 1-100, albo -1 gdy bez zmiany jasnosci */
        public int brightness = -1;
        /** Temperatura w stopniach C dla termostatu/ogrzewania, albo -1 gdy bez zmiany */
        public int temperature = -1;

        public Act() {}

        public Act(String deviceId, boolean on, int brightness) {
            this.deviceId = deviceId;
            this.on = on;
            this.brightness = brightness;
        }

        public Act(String deviceId, boolean on, int brightness, int temperature) {
            this(deviceId, on, brightness);
            this.temperature = temperature;
        }
    }
}
