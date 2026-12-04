package com.smarthub.backend.smarthome;

import java.util.ArrayList;
import java.util.List;

/**
 * Urzadzenie domu w tym samym ksztalcie co SmartDevice we frontendzie (homeStore.ts):
 * type = light | thermostat | lock | tv | plug | blinds, value = jasnosc % (light) albo temperatura C (thermostat).
 * Dla lock: isOn = zamkniete.
 */
public class SmartDevice {
    public String id;
    public String name;
    public String room;
    public String type;
    public boolean isOn;
    public Integer value;
    /** Inne nazwy, po ktorych domownik moze wolac urzadzenie ("lampka", "żyrandol"). */
    public List<String> aliases = new ArrayList<>();
    /** Tylko dorosli moga sterowac (np. zamek drzwi). */
    public boolean adultsOnly;
    /** Sterownik: "sim" (symulacja) albo np. "tuya" dla prawdziwej zarowki. */
    public String driver = "sim";

    public SmartDevice() {
    }

    public SmartDevice(String id, String name, String room, String type, boolean isOn, Integer value) {
        this.id = id;
        this.name = name;
        this.room = room;
        this.type = type;
        this.isOn = isOn;
        this.value = value;
        this.adultsOnly = "lock".equals(type);
    }

    public SmartDevice aliases(String... names) {
        this.aliases.addAll(List.of(names));
        return this;
    }

    public SmartDevice copy() {
        SmartDevice d = new SmartDevice(id, name, room, type, isOn, value);
        d.aliases = new ArrayList<>(aliases);
        d.adultsOnly = adultsOnly;
        d.driver = driver;
        return d;
    }

    public boolean isLight() {
        return "light".equals(type);
    }

    public boolean isHeating() {
        return "thermostat".equals(type) || "heating".equals(type);
    }
}
