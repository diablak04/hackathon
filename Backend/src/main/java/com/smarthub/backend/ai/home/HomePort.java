package com.smarthub.backend.ai.home;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Jedyne miejsce, przez ktore AI dotyka domu.
 * Teraz: SimulatedHome. Przy laczeniu z Backend/: adapter na SmartHomeService kolegi.
 */
public interface HomePort {

    /** Wszystkie urzadzenia (kopie). */
    List<SmartDevice> devices();

    Optional<SmartDevice> byId(String id);

    /**
     * Zmiana stanu. on == null = bez zmiany wl/wyl; value == null = bez zmiany jasnosci/temperatury.
     * actor = kto/co zmienia (do logu), np. "AI (Michał)" albo "automatyzacja a1b2".
     */
    SmartDevice apply(String deviceId, Boolean on, Integer value, String actor);

    /** Powiadomienie o zmianie (np. do odswiezenia UI). */
    void onChange(Consumer<SmartDevice> listener);
}
