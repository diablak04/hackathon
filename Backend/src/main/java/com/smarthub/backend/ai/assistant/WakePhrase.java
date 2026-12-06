package com.smarthub.backend.ai.assistant;

import java.text.Normalizer;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slowo wybudzajace "Hej Dom". Tablet nasluchuje ciagle (tylko gdy hub jest odblokowany), kazda wypowiedz idzie do
 * Whispera, a do AI trafia WYLACZNIE to, co zaczyna sie od "Hej Dom" - reszta rozmow w pokoju jest ignorowana.
 * Whisper zapisuje to roznie ("Hej, Dom!", "Hey dom", "Hejdom", "Ej domu"), wiec porownujemy po normalizacji.
 */
final class WakePhrase {

    private WakePhrase() {
    }

    /** Na poczatku wypowiedzi (dopuszczamy jedno-dwa slowa przed, np. "no hej dom"). */
    private static final Pattern WAKE = Pattern.compile(
            "^(?:\\S+\\s+){0,2}?(?:hej|hey|hejka|ej|hi|halo|okej|ok)\\s*(?:dom|domu|dome|domek|domku|domie|domo)\\b\\s*");

    /**
     * @return pusty = brak "Hej Dom" (ignoruj); "" = samo "Hej Dom" (czekaj na polecenie); inaczej polecenie po nim
     */
    static Optional<String> strip(String transcript) {
        if (transcript == null) return Optional.empty();
        String original = transcript.trim();
        String norm = normalize(original);
        Matcher m = WAKE.matcher(norm);
        if (!m.find()) return Optional.empty();
        int words = m.group().trim().split("\\s+").length;
        return Optional.of(dropWords(original, words));
    }

    /** Slowo wykryte juz przez openWakeWord ("Hey Jarvis") - Whisper zapisuje je roznie, a czasem jako "Hej Dom". */
    private static final Pattern DETECTED = Pattern.compile(
            "^(?:\\S+\\s+)?(?:(?:hej|hey|hi|ej|ok|okej)\\s*)?"
                    + "(?:jarvis|jarvisie|jarwis|jarwisie|dzarwis|dzarwisie|dzarvis|dzarvisie|dzawis|jervis|travis|charvis|"
                    + "dom|domu|dome|domek|domku|domie|domo)\\b\\s*");

    /**
     * Wybudzenie potwierdzil juz openWakeWord: usuwamy slowo z poczatku, jesli Whisper je zapisal.
     * "" = samo slowo (czekaj na polecenie); reszta = polecenie (takze gdy Whisper slowa nie zapisal).
     */
    static String stripDetected(String transcript) {
        if (transcript == null) return "";
        String original = transcript.trim();
        Matcher m = DETECTED.matcher(normalize(original));
        if (!m.find()) return original;
        return dropWords(original, m.group().trim().split("\\s+").length);
    }

    /** Male litery, bez polskich znakow i interpunkcji ("Hej, Dom!" -> "hej dom"); liczba slow bez zmian. */
    static String normalize(String s) {
        String n = Normalizer.normalize(s.toLowerCase().replace('ł', 'l'), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Usuwa pierwsze {@code n} slow z oryginalu (z interpunkcja), np. "Hej, Dom! Zgaś światło." -> "Zgaś światło." */
    private static String dropWords(String original, int n) {
        String[] tokens = original.split("\\s+");
        int dropped = 0;
        int i = 0;
        // "Hejdom" to jedno slowo w oryginale, ale dwa po normalizacji - liczymy slowa po normalizacji
        while (i < tokens.length && dropped < n) {
            String t = normalize(tokens[i]);
            dropped += t.isEmpty() ? 0 : t.split("\\s+").length;
            i++;
        }
        StringBuilder rest = new StringBuilder();
        for (; i < tokens.length; i++) rest.append(rest.isEmpty() ? "" : " ").append(tokens[i]);
        String r = rest.toString().replaceFirst("^[\\p{Punct}\\s]+", "").trim();
        return r.isEmpty() ? "" : Character.toUpperCase(r.charAt(0)) + r.substring(1);
    }
}
