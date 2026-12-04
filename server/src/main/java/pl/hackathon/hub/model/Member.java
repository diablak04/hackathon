package pl.hackathon.hub.model;

import java.util.ArrayList;
import java.util.List;

/** Domownik. Twarz zapisujemy tylko jako wektory cech (bez zdjec). */
public class Member {
    public String id;
    public String name;
    /** dorosly albo dziecko */
    public String role = "dorosly";
    /** Wektory cech twarzy liczone w przegladarce. */
    public List<List<Double>> faces = new ArrayList<>();

    public boolean isAdult() {
        return !"dziecko".equals(role);
    }
}
