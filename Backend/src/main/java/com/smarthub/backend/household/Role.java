package com.smarthub.backend.household;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static com.smarthub.backend.household.Permission.*;

/** Role domownikow i ich bazowe uprawnienia (zasady i zgody moga je dalej zawezic / poszerzyc). */
public enum Role {
    /** Jeden na dom. Wszystko, w tym jako jedyny dodaje i usuwa osoby oraz zmienia role. */
    OWNER(EnumSet.allOf(Permission.class), "właściciel"),
    /** "Drugi rodzic": wszystko poza zarzadzaniem osobami. */
    ADMIN(EnumSet.complementOf(EnumSet.of(MANAGE_MEMBERS)), "admin"),
    /** Dorosly domownik. */
    USER(EnumSet.of(CONTROL_DEVICES, CONTROL_LOCKS, MANAGE_AUTOMATIONS, WATCH_TV, PLAY_MUSIC, OWN_TASKS,
            TOGGLE_GUEST_MODE), "dorosły"),
    /** Dziecko: bez zamkow i automatyzacji; telewizje ograniczaja zasady (godziny). */
    CHILD(EnumSet.of(CONTROL_DEVICES, WATCH_TV, PLAY_MUSIC, OWN_TASKS), "dziecko"),
    /** Wspolne konto goscia - tylko gdy Tryb Goscia jest wlaczony. */
    GUEST(EnumSet.of(WATCH_TV, PLAY_MUSIC, OWN_TASKS), "gość");

    private final Set<Permission> permissions;
    private final String label;

    Role(Set<Permission> permissions, String label) {
        this.permissions = Collections.unmodifiableSet(permissions);
        this.label = label;
    }

    public boolean has(Permission p) {
        return permissions.contains(p);
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public String getLabel() {
        return label;
    }
}
