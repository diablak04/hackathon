package com.smarthub.backend.household;

/**
 * Porownanie odciskow twarzy - wierna kopia {@code human.match} z @vladmandic/human 3.3.6
 * (odleglosc euklidesowa x25, normalizacja do 0..1 w zakresie 0.2..0.8), zeby progi znaczyly to samo
 * co w przegladarce (np. 0.62 = "to ta osoba").
 */
public final class FaceMatcher {

    private static final double MULTIPLIER = 25;
    private static final double MIN = 0.2;
    private static final double MAX = 0.8;

    private FaceMatcher() {
    }

    /** Odleglosc jak human.match.distance (order 2). Rozne dlugosci = brak dopasowania. */
    public static double distance(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) return Double.MAX_VALUE;
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            double d = a[i] - b[i];
            sum += d * d;
        }
        return Math.round(100 * MULTIPLIER * sum) / 100.0;
    }

    /** Podobienstwo 0..1 (1 = identyczne), jak human.match.similarity. */
    public static double similarity(float[] a, float[] b) {
        return normalize(distance(a, b));
    }

    static double normalize(double dist) {
        if (dist == 0) return 1;
        if (dist == Double.MAX_VALUE) return 0;
        double root = Math.sqrt(dist);
        double norm = (1 - (root / 100) - MIN) / (MAX - MIN);
        return Math.round(100 * Math.max(Math.min(norm, 1), 0)) / 100.0;
    }
}
