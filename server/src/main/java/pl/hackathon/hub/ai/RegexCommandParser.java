package pl.hackathon.hub.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pl.hackathon.hub.model.Device;
import pl.hackathon.hub.model.Member;

/**
 * Zapasowy parser polecen bez AI: dziala offline i bez klucza API.
 * Rozumie proste polecenia typu "o 19 zgas swiatlo", "za 30 sekund wlacz ekspres", "codziennie o 7 odslon rolety".
 */
public final class RegexCommandParser {
    private static final Map<String, Integer> HOUR_WORDS = new LinkedHashMap<>();

    static {
        String[] tens = {"dwudziestej"};
        String[] units = {"pierwszej", "drugiej", "trzeciej", "czwartej", "piątej", "szóstej", "siódmej",
                "ósmej", "dziewiątej", "dziesiątej", "jedenastej", "dwunastej", "trzynastej", "czternastej",
                "piętnastej", "szesnastej", "siedemnastej", "osiemnastej", "dziewiętnastej"};
        // Najpierw zlozone ("dwudziestej pierwszej"), potem proste.
        for (int i = 0; i < 3; i++) HOUR_WORDS.put(tens[0] + " " + units[i], 21 + i);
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

    private RegexCommandParser() {}

    public static ParsedCommand parse(String raw, Member member, List<Device> devices) {
        String text = raw.toLowerCase(Locale.forLanguageTag("pl")).trim();
        ParsedCommand cmd = new ParsedCommand();
        String name = member != null ? member.name : null;

        // --- Kiedy ---
        Matcher in = IN.matcher(text);
        Matcher at = AT_DIGITS.matcher(text);
        if (in.find()) {
            int n = amount(in.group(1));
            String unit = in.group(2);
            int seconds = unit.startsWith("sekund") ? n : unit.startsWith("minut") ? n * 60 : n * 3600;
            if ("pół".equals(in.group(1))) seconds = unit.startsWith("minut") ? 30 : unit.startsWith("godzin") ? 1800 : 1;
            cmd.triggerType = "in";
            cmd.delaySeconds = Math.max(1, seconds);
        } else if (at.find()) {
            int h = Integer.parseInt(at.group(1));
            int m = at.group(2) != null ? Integer.parseInt(at.group(2)) : 0;
            cmd.triggerType = "at";
            cmd.time = hm(evening(text, h), m);
        } else {
            for (Map.Entry<String, Integer> e : HOUR_WORDS.entrySet()) {
                if (text.contains("o " + e.getKey())) {
                    cmd.triggerType = "at";
                    cmd.time = hm(evening(text, e.getValue()), 0);
                    break;
                }
            }
        }
        if (text.contains("codziennie") || text.contains("każdego dnia") || text.contains("co dzień")) {
            cmd.repeat = "daily";
        }

        // --- Co ---
        Boolean on = null;
        if (text.matches("(?U).*\\b(zgaś|zgasić|zgas|wyłącz|wyłączyć|wylacz)\\b.*")) on = false;
        else if (text.matches("(?U).*\\b(włącz|włączyć|wlacz|zapal|zapalić)\\b.*")) on = true;
        boolean close = text.matches("(?U).*\\b(zamknij|zamknąć|zasłoń|zasłonić|opuść)\\b.*");
        boolean open = text.matches("(?U).*\\b(otwórz|otworzyć|odsłoń|odsłonić|podnieś|odblokuj)\\b.*");

        List<Device> targets = new ArrayList<>();
        boolean allLights = text.contains("wszystkie światła") || text.contains("wszystkie lampy");
        for (Device d : devices) {
            if (allLights && "light".equals(d.type)) {
                targets.add(d);
                continue;
            }
            boolean byName = text.contains(d.name.toLowerCase());
            boolean byAlias = d.aliases.stream().anyMatch(a -> !a.equals(d.room) && text.contains(stem(a)));
            boolean everything = text.contains("wszystko") || text.contains("wszystkie urządzenia");
            boolean byRoom = everything && (roomStem(text, d.room) || !mentionsAnyRoom(text, devices));
            if ("light".equals(d.type) && !byName && !byAlias) {
                byRoom |= (text.contains("świat") || text.contains("lamp")) && roomStem(text, d.room);
            }
            if (byName || byAlias || byRoom) targets.add(d);
        }
        // Kilka swiatel naraz: wygrywa najdokladniejsza nazwa ("lampka" > "lampa"), potem pokoj, potem salon.
        if (!allLights && targets.stream().filter(d -> "light".equals(d.type)).count() > 1) {
            List<Device> lights = targets.stream().filter(d -> "light".equals(d.type)).toList();
            int best = lights.stream().mapToInt(d -> matchScore(text, d)).max().orElse(0);
            List<Device> top = lights.stream().filter(d -> matchScore(text, d) == best).toList();
            List<Device> inRoom = top.stream().filter(d -> roomStem(text, d.room)).toList();
            Device pick = top.size() == 1 ? top.get(0)
                    : !inRoom.isEmpty() ? inRoom.get(0)
                    : top.stream().filter(d -> "salon".equals(d.room)).findFirst().orElse(top.get(0));
            targets.removeIf(d -> "light".equals(d.type) && d != pick);
        }
        // Kilka urzadzen tego samego typu (np. dwa termostaty): jesli padl pokoj, zostaw tylko te z tego pokoju.
        if (mentionsAnyRoom(text, devices)) {
            List<Device> snapshot = List.copyOf(targets);
            for (Device d : snapshot) {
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

        for (Device d : targets) {
            Boolean state = on;
            if (state == null && (open || close)) {
                state = switch (d.type) {
                    case "lock" -> close;
                    case "blinds" -> open;
                    default -> null;
                };
            }
            if (state == null && brightness != null && "light".equals(d.type)) state = true;
            if (state == null && temperature != null && isHeating(d)) state = true;
            if (state != null) {
                cmd.actions.add(new ParsedCommand.Act(d.id, state,
                        brightness != null && "light".equals(d.type) ? brightness : -1,
                        temperature != null && isHeating(d) && state ? temperature : -1));
            }
        }

        if (cmd.actions.isEmpty()) {
            cmd.understood = false;
            cmd.reply = (name != null ? name + ", nie" : "Nie") + " zrozumiałem. Powiedz np. „o 19 zgaś światło w salonie”.";
            return cmd;
        }
        cmd.understood = true;
        cmd.summary = sentence(cmd, devices);
        cmd.reply = (name != null ? "Jasne, " + name + ". " : "Jasne. ") + cmd.summary;
        return cmd;
    }

    static boolean isHeating(Device d) {
        return "heating".equals(d.type) || "thermostat".equals(d.type);
    }

    private static boolean mentionsAnyRoom(String text, List<Device> devices) {
        return devices.stream().anyMatch(d -> roomStem(text, d.room));
    }

    /** Dlugosc najdluzszej pasujacej nazwy urzadzenia (0 = dopasowanie tylko po pokoju). */
    private static int matchScore(String text, Device d) {
        int score = text.contains(d.name.toLowerCase(Locale.forLanguageTag("pl"))) ? d.name.length() : 0;
        for (String a : d.aliases) {
            if (!a.equals(d.room) && text.contains(stem(a))) score = Math.max(score, a.length());
        }
        // Wymieniony pokoj jest wazniejszy niz ogolne "swiatlo".
        return score + (roomStem(text, d.room) ? 100 : 0);
    }

    /** "lampka" pasuje tez do "lampke", "lampki" itd. */
    private static String stem(String word) {
        String w = word.toLowerCase(Locale.forLanguageTag("pl"));
        return w.length() > 4 ? w.substring(0, w.length() - 1) : w;
    }

    private static boolean roomStem(String text, String room) {
        String stem = room.length() > 5 ? room.substring(0, room.length() - 2) : room;
        return text.contains(stem);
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

    private static String sentence(ParsedCommand cmd, List<Device> devices) {
        StringBuilder what = new StringBuilder();
        String lastVerb = null;
        for (ParsedCommand.Act a : cmd.actions) {
            Device d = devices.stream().filter(x -> x.id.equals(a.deviceId)).findFirst().orElseThrow();
            String v = a.brightness > 0 || a.temperature > 0 ? "ustawię" : verb(d, a.on);
            boolean duplicateName = devices.stream().anyMatch(x -> x != d && x.name.equalsIgnoreCase(d.name));
            String deviceName = accusative(d.name.toLowerCase(Locale.forLanguageTag("pl")))
                    + (duplicateName && !d.room.isBlank() ? " (" + d.room + ")" : "")
                    + (a.brightness > 0 ? " na " + a.brightness + "%" : "")
                    + (a.temperature > 0 ? " na " + a.temperature + "°C" : "");
            if (lastVerb == null) {
                what.append(v).append(cmd.actions.size() > 1 ? ": " : " ").append(deviceName);
            } else {
                what.append(", ").append(v.equals(lastVerb) ? "" : v + ": ").append(deviceName);
            }
            lastVerb = v;
        }
        String when = switch (cmd.triggerType) {
            case "at" -> ("daily".equals(cmd.repeat) ? "Codziennie o " : "O ") + cmd.time + " ";
            case "in" -> "Za " + human(cmd.delaySeconds) + " ";
            default -> "";
        };
        return when.isEmpty()
                ? capitalize(what.toString()) + "."
                : when + what + ".";
    }

    /** Prosta odmiana do biernika: "lampka nocna" -> "lampkę nocną". Po przyimku nic nie zmieniamy. */
    static String accusative(String name) {
        String[] words = name.split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.equals("w") || w.equals("na") || w.equals("do") || w.equals("przy")) break;
            if (w.length() > 2 && w.endsWith("a")) {
                words[i] = w.substring(0, w.length() - 1) + (i == 0 ? "ę" : "ą");
            }
        }
        return String.join(" ", words);
    }

    private static String verb(Device d, boolean on) {
        return switch (d.type) {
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
