package pl.hackathon.hub.model;

import java.util.ArrayList;
import java.util.List;

/** Urzadzenie w domu. Wszystkie typy maja stan wlacz/wylacz; swiatla maja tez jasnosc. */
public class Device {
    /** light, plug, blinds, heating, lock */
    public String type;
    public String id;
    public String name;
    public String room;
    /** Inne nazwy, ktorymi domownicy moga okreslac urzadzenie. */
    public List<String> aliases = new ArrayList<>();
    /** light/plug/heating: wlaczone; blinds: otwarte; lock: zamkniete. */
    public boolean on;
    /** 1-100, tylko dla swiatel. */
    public Integer brightness;
    /** Tylko dorosli moga sterowac (np. zamek drzwi). */
    /** Temperatura zadana (termostat), w stopniach C */
    public Integer temperature;
    public boolean restricted;
    /** sim = symulacja, tuya = prawdziwa zarowka przez Tuya Cloud. */
    public String driver = "sim";

    public Device() {}

    public Device(String id, String type, String name, String room, List<String> aliases) {
        this.id = id;
        this.type = type;
        this.name = name;
        this.room = room;
        this.aliases = new ArrayList<>(aliases);
        if ("light".equals(type)) this.brightness = 80;
    }
}
