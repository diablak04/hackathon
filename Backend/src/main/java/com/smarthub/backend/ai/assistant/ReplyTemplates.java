package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.ai.home.SmartDevice;

import java.util.ArrayList;
import java.util.List;

/**
 * Potwierdzenie po polsku zlozone z tego, co dom FAKTYCZNIE zrobil (TurnContext.done / denied).
 * Dzieki temu model jest wolany raz (decyzja + narzedzie), a nie drugi raz tylko po to, zeby ulozyc zdanie -
 * i odpowiedz nigdy nie twierdzi czegos, czego nie bylo.
 */
final class ReplyTemplates {

    private ReplyTemplates() {
    }

    static String build(TurnContext turn, HomePort home) {
        String name = turn.userName();
        if (turn.done().isEmpty()) {
            String reasons = String.join(" ", turn.denied().stream().distinct().toList());
            return (name != null ? "Przykro mi, " + name + ". " : "Przykro mi. ") + reasons;
        }
        List<String> parts = new ArrayList<>();
        for (TurnContext.Done d : turn.done()) {
            parts.add(switch (d.kind()) {
                case "now" -> device(d, home);
                case "automation" -> "Zaplanowane: " + lowerFirst(trimDot(d.summary())) + ".";
                case "cancel" -> "Automatyzacja anulowana.";
                default -> trimDot(d.summary()) + ".";
            });
        }
        String out = (name != null ? "Gotowe, " + name + ". " : "Gotowe. ") + String.join(" ", parts);
        if (!turn.denied().isEmpty()) out += " Nie wszystko się udało: " + String.join(" ", turn.denied().stream().distinct().toList());
        return out;
    }

    private static String device(TurnContext.Done d, HomePort home) {
        SmartDevice dev = home.byId(d.deviceId()).orElse(null);
        if (dev == null) return d.deviceId() + " zmienione.";
        boolean fem = feminine(dev.name);
        String label = dev.name + (sameNameElsewhere(dev, home) ? " (" + dev.room + ")" : "");
        if ("lock".equals(dev.type)) {
            return label + (dev.isOn ? " zamknięty." : " otwarty.");
        }
        if (Boolean.FALSE.equals(d.on())) {
            return label + (fem ? " wyłączona." : " wyłączony.");
        }
        if (d.value() != null) {
            String v = dev.isHeating() ? dev.value + "°C" : "jasność " + dev.value + "%";
            return label + (dev.isHeating() ? (fem ? " ustawiona na " : " ustawiony na ") + v : ": " + v) + ".";
        }
        return label + (fem ? " włączona." : " włączony.");
    }

    /** "Lampa główna", "Taśma LED TV", "Lampka nocna" -> rodzaj zenski; "Telewizor", "Termostat", "Zamek" -> meski. */
    private static boolean feminine(String name) {
        String first = name.split(" ")[0].toLowerCase();
        return first.endsWith("a");
    }

    private static boolean sameNameElsewhere(SmartDevice d, HomePort home) {
        return home.devices().stream().anyMatch(o -> !o.id.equals(d.id) && o.name.equalsIgnoreCase(d.name));
    }

    private static String trimDot(String s) {
        if (s == null) return "";
        String t = s.trim();
        return t.endsWith(".") ? t.substring(0, t.length() - 1) : t;
    }

    private static String lowerFirst(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
