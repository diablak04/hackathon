package com.smarthub.backend.household;

/**
 * Pojedyncze uprawnienia w hubie. Role (patrz {@link Role}) to zestawy tych uprawnien.
 *
 * <p>{@code grantable} = rodzic moze dac na nie jednorazowa zgode (PIN) albo ograniczyc je zasada
 * (godziny, blokada). Uprawnien zarzadczych nie da sie "pozyczyc".
 */
public enum Permission {
    MANAGE_MEMBERS(false, "zarządzanie domownikami"),
    MANAGE_RULES(false, "limity i zasady"),
    GRANT_OVERRIDE(false, "zgody wyjątkowe"),
    TOGGLE_GUEST_MODE(false, "tryb gościa"),
    ASSIGN_TASKS(false, "zadania dla innych"),

    CONTROL_DEVICES(true, "sterowanie urządzeniami"),
    CONTROL_LOCKS(true, "zamki i drzwi"),
    MANAGE_AUTOMATIONS(true, "automatyzacje"),
    WATCH_TV(true, "telewizja"),
    PLAY_MUSIC(true, "muzyka"),
    OWN_TASKS(true, "własne zadania");

    private final boolean grantable;
    private final String label;

    Permission(boolean grantable, String label) {
        this.grantable = grantable;
        this.label = label;
    }

    public boolean isGrantable() {
        return grantable;
    }

    public String getLabel() {
        return label;
    }
}
