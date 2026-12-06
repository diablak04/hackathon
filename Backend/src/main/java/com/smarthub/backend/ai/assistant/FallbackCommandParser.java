package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.ai.home.SmartDevice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser polecen bez modelu jezykowego: dziala offline i bez klucza API, zeby demo nie padlo przy braku internetu.
 * Rozumie proste polecenia: "o 19 zgaś światło", "za 30 sekund włącz telewizor", "codziennie o 7 zamknij drzwi",
 * "ustaw termostat w sypialni na 19 stopni", "wieczorem o 8 zgaś wszystkie światła".
 */
public final class FallbackCommandParser {

    /** Wynik: understood=false -> reply z prosba o doprecyzowanie. triggerType: now | at | in. */
    public record Result(boolean understood, String reply, String summary, String triggerType, String time,
                         Integer delaySeconds, String repeat, List<Automation.Action> actions) {
    }

    private static final Locale PL = Locale.forLanguageTag("pl");
    private static final Map<String, Integer> HOUR_WORDS = new LinkedHashMap<>();

    static {
        String[] units = {"pierwszej", "drugiej", "trzeciej", "czwartej", "piątej", "szóstej", "siódmej",
                "ósmej", "dziewiątej", "dziesiątej", "jedenastej", "dwunastej", "trzynastej", "czternastej",
                "piętnastej", "szesnastej", "siedemnastej", "osiemnastej", "dziewiętnastej"};
        for (int i = 0; i < 3; i++) HOUR_WORDS.put("dwudziestej " + units[i], 21 + i);
        HOUR_WORDS.put("dwudziestej", 20);
        HOUR_WORDS.put("północy", 0);
        HOUR_WORDS.put("południu", 12);
        for (int i = 0; i < units.length; i++) HOUR_WORDS.put(units[i], i + 1);
    }

    private static final Pattern AT_DIGITS = Pattern.compile("(?U)\\bo\\s+(?:godz(?:inie|\\.)?\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?");
    private static final Pattern IN = Pattern.compile(
            "(?U)\\bza\\s+(?:(\\d+|pół|jedną|dwie|trzy|pięć|dziesięć)\\s+)?(sekund\\w*|minut\\w*|godzin\\w*)");
    private static final Pattern PERCENT = Pattern.compile("(\\d{1,3})\\s*(?:%|procent)");
    private static final Pattern DEGREES = Pattern.compile("(?U)(\\d{1,2})(?:[,.]5)?\\s*(?:°|stopn|stopie)");

    /** Urzadzenie znormalizowane do porownan (male litery). */
    private record D(SmartDevice src, String name, String room, String type, List<String> aliases) {
        static D of(SmartDevice s) {
            return new D(s, s.name.toLowerCase(PL), s.room == null ? "" : s.room.toLowerCase(PL), s.type,
                    s.aliases.stream().map(a -> a.toLowerCase(PL)).toList());
        }

        boolean light() {
            return "light".equals(type);
        }

        boolean heating() {
            return "thermostat".equals(type) || "heating".equals(type);
        }
    }

    private FallbackCommandParser() {
    }

    public static Result parse(String raw, String userName, List<SmartDevice> all) {
        String text = raw.toLowerCase(PL).trim();
        List<D> devices = all.stream().map(D::of).toList();

        // --- Kiedy ---
        String triggerType = "now";
        String time = null;
        Integer delay = null;
        Matcher in = IN.matcher(text);
        Matcher at = AT_DIGITS.matcher(text);
        if (in.find()) {
            int n = amount(in.group(1));
            String unit = in.group(2);
            int seconds = unit.startsWith("sekund") ? n : unit.startsWith("minut") ? n * 60 : n * 3600;
            if ("pół".equals(in.group(1))) seconds = unit.startsWith("minut") ? 30 : unit.startsWith("godzin") ? 1800 : 1;
            triggerType = "in";
            delay = Math.max(1, seconds);
        } else if (at.find()) {
            int h = Integer.parseInt(at.group(1));
            int m = at.group(2) != null ? Integer.parseInt(at.group(2)) : 0;
            triggerType = "at";
            time = hm(evening(text, h), m);
        } else {
            for (Map.Entry<String, Integer> e : HOUR_WORDS.entrySet()) {
                if (text.contains("o " + e.getKey())) {
                    triggerType = "at";
                    time = hm(evening(text, e.getValue()), 0);
                    break;
                }
            }
        }
        String repeat = text.contains("codziennie") || text.contains("każdego dnia") || text.contains("co dzień")
                ? "daily" : "once";

        // --- Co ---
        Boolean on = null;
        if (text.matches("(?U).*\\b(zgaś|zgasić|zgas|wyłącz|wyłączyć|wylacz)\\b.*")) on = false;
        else if (text.matches("(?U).*\\b(włącz|włączyć|wlacz|zapal|zapalić)\\b.*")) on = true;
        boolean close = text.matches("(?U).*\\b(zamknij|zamknąć|zablokuj|zasłoń|opuść)\\b.*");
        boolean open = text.matches("(?U).*\\b(otwórz|otworzyć|odblokuj|odsłoń|podnieś)\\b.*");

        List<D> targets = new ArrayList<>();
        boolean allLights = text.contains("wszystkie światła") || text.contains("wszystkie lampy");
        boolean everything = text.contains("wszystko") || text.contains("wszystkie urządzenia");
        for (D d : devices) {
            if (allLights && d.light()) {
                targets.add(d);
                continue;
            }
            boolean byName = text.contains(d.name);
            boolean byAlias = d.aliases.stream().anyMatch(a -> text.contains(stem(a)));
            boolean byRoom = everything && (roomStem(text, d.room) || !mentionsAnyRoom(text, devices));
            if (d.light() && !byName && !byAlias) {
                byRoom |= (text.contains("świat") || text.contains("lamp")) && roomStem(text, d.room);
            }
            if (byName || byAlias || byRoom) targets.add(d);
        }
        // Kilka swiatel: wygrywa najdokladniejsza nazwa ("lampka" > "lampa"), potem pokoj, potem salon.
        if (!allLights && !everything && targets.stream().filter(D::light).count() > 1) {
            List<D> lights = targets.stream().filter(D::light).toList();
            int best = lights.stream().mapToInt(d -> matchScore(text, d)).max().orElse(0);
            List<D> top = lights.stream().filter(d -> matchScore(text, d) == best).toList();
            List<D> inRoom = top.stream().filter(d -> roomStem(text, d.room)).toList();
            D pick = top.size() == 1 ? top.get(0)
                    : !inRoom.isEmpty() ? inRoom.get(0)
                    : top.stream().filter(d -> "salon".equals(d.room)).findFirst().orElse(top.get(0));
            targets.removeIf(d -> d.light() && d != pick);
        }
        // Kilka urzadzen tego samego typu (np. dwa termostaty): jesli padl pokoj, zostaw te z pokoju.
        if (mentionsAnyRoom(text, devices)) {
            List<D> snapshot = List.copyOf(targets);
            for (D d : snapshot) {
                boolean sameTypeInRoom = snapshot.stream()
                        .anyMatch(x -> x != d && x.type.equals(d.type) && roomStem(text, x.room));
                if (!roomStem(text, d.room) && sameTypeInRoom) targets.remove(d);
            }
        }

        Integer brightness = null;
        Matcher pct = PERCENT.matcher(text);
        if (pct.find()) brightness = Math.max(1, Math.min(100, Integer.parseInt(pct.group(1))));
        Integer temperature = null;
        Matcher deg = DEGREES.matcher(text);
        if (deg.find()) temperature = Math.max(5, Math.min(30, Integer.parseInt(deg.group(1))));

        List<Automation.Action> actions = new ArrayList<>();
        List<String> parts = new ArrayList<>();
        for (D d : targets) {
            Boolean state = on;
            if (state == null && (open || close)) {
                state = switch (d.type) {
                    case "lock" -> close;
                    case "blinds" -> open;
                    default -> null;
                };
            }
            Integer value = brightness != null && d.light() ? brightness : temperature != null && d.heating() ? temperature : null;
            if (state == null && value != null) state = true;
            if (state == null) continue;
            actions.add(new Automation.Action(d.src.id, state, value));
            boolean duplicateName = devices.stream().anyMatch(x -> x != d && x.name.equals(d.name));
            String label = accusative(d.name) + (duplicateName && !d.room.isBlank() ? " (" + d.room + ")" : "");
            parts.add(value != null
                    ? "ustawię " + label + " na " + value + (d.heating() ? "°C" : "%")
                    : verb(d.type, state) + " " + label);
        }

        if (actions.isEmpty()) {
            return new Result(false, (userName != null ? userName + ", nie" : "Nie")
                    + " zrozumiałem. Powiedz np. „o 19 zgaś światło w salonie”.", null, null, null, null, null, List.of());
        }
        String when = switch (triggerType) {
            case "at" -> ("daily".equals(repeat) ? "Codziennie o " : "O ") + time + " ";
            case "in" -> "Za " + human(delay) + " ";
            default -> "";
        };
        String what = String.join(", ", parts);
        String summary = when.isEmpty() ? capitalize(what) + "." : when + what + ".";
        String reply = (userName != null ? "Jasne, " + userName + ". " : "Jasne. ") + summary;
        return new Result(true, reply, summary, triggerType, time, delay, repeat, actions);
    }

    private static int matchScore(String text, D d) {
        int score = text.contains(d.name) ? d.name.length() : 0;
        for (String a : d.aliases) {
            if (text.contains(stem(a))) score = Math.max(score, a.length());
        }
        return score + (roomStem(text, d.room) ? 100 : 0);
    }

    private static boolean mentionsAnyRoom(String text, List<D> devices) {
        return devices.stream().anyMatch(d -> roomStem(text, d.room));
    }

    private static String stem(String w) {
        return w.length() > 4 ? w.substring(0, w.length() - 1) : w;
    }

    private static boolean roomStem(String text, String room) {
        if (room.isBlank()) return false;
        String s = room.length() > 5 ? room.substring(0, room.length() - 2) : room;
        return text.contains(s);
    }

    private static int evening(String text, int h) {
        if (h < 12 && (text.contains("wieczorem") || text.contains("po południu") || text.contains("wieczór"))) return h + 12;
        return h == 24 ? 0 : h;
    }

    private static String hm(int h, int m) {
        return String.format("%02d:%02d", Math.min(h, 23), Math.min(m, 59));
    }

    private static int amount(String s) {
        if (s == null) return 1;
        return switch (s) {
            case "pół" -> 0;
            case "jedną" -> 1;
            case "dwie" -> 2;
            case "trzy" -> 3;
            case "pięć" -> 5;
            case "dziesięć" -> 10;
            default -> Integer.parseInt(s);
        };
    }

    /** "lampka nocna" -> "lampkę nocną". Po przyimku nic nie zmieniamy. */
    static String accusative(String name) {
        String[] words = name.split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.equals("w") || w.equals("na") || w.equals("do") || w.equals("przy")) break;
            if (w.length() > 2 && w.endsWith("a")) words[i] = w.substring(0, w.length() - 1) + (i == 0 ? "ę" : "ą");
        }
        return String.join(" ", words);
    }

    private static String verb(String type, boolean on) {
        return switch (type) {
            case "lock" -> on ? "zamknę" : "otworzę";
            case "blinds" -> on ? "odsłonię" : "zasłonię";
            case "light" -> on ? "zapalę" : "zgaszę";
            default -> on ? "włączę" : "wyłączę";
        };
    }

    private static String human(int s) {
        if (s % 3600 == 0) return (s / 3600) + " h";
        if (s % 60 == 0) return (s / 60) + " min";
        return s + " s";
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
