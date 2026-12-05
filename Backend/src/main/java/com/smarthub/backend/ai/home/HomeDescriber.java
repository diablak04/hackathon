package com.smarthub.backend.ai.home;

import java.util.ArrayList;
import java.util.List;

/** Opisy urzadzen po polsku: do promptu modelu i historii zmian. */
public final class HomeDescriber {

    private HomeDescriber() {
    }

    public static String state(SmartDevice d) {
        if ("lock".equals(d.type)) return d.isOn ? "zamknięty" : "otwarty";
        String s = d.isOn ? "włączone" : "wyłączone";
        if (d.isOn && d.value != null) s += d.isLight() ? " " + d.value + "%" : d.isHeating() ? " " + d.value + "°C" : "";
        return s;
    }

    /** Lista urzadzen do promptu modelu. */
    public static String describe(List<SmartDevice> list) {
        List<String> lines = new ArrayList<>();
        for (SmartDevice d : list) {
            lines.add("- " + d.id + ": " + d.name + " (pokój: " + d.room + ", typ: " + d.type
                    + (d.adultsOnly ? ", tylko dla dorosłych" : "") + ", teraz: " + state(d) + ")");
        }
        return String.join("\n", lines);
    }
}
