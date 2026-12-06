package com.smarthub.backend.automation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Automatyzacja wygenerowana przez AI z polecenia domownika, np. "o 19 zgaś światło".
 * To jest "kod", ktory hub wykonuje: kiedy (trigger) + co (actions).
 */
public class Automation {
    public String id;
    /** Opis na liste, np. "O 19:00 zgaś lampę główną". */
    public String summary;
    /** Oryginalne polecenie. */
    public String command;
    public String ownerName;
    /** Domownik, ktory utworzyl (z biletu Face ID). */
    public java.util.UUID ownerId;
    /** at = o godzinie (time), in = za delaySeconds, temp = gdy temperatura przekroczy prog (czujnik) */
    public String triggerType;
    public String time;
    public Integer delaySeconds;
    /** temp: below (spadnie ponizej) | above (wzrosnie powyzej) */
    public String tempOp;
    public Double tempValue;
    /** temp: pokoj czujnika; null = dowolny czujnik */
    public String tempRoom;
    /** once | daily | always (temp: za kazdym razem, gdy prog zostanie przekroczony) */
    public String repeat = "once";
    public List<Action> actions = new ArrayList<>();
    /** active | done | cancelled | missed (backend byl wylaczony w chwili wykonania) */
    public String status = "active";
    public LocalDateTime nextFire;
    public LocalDateTime createdAt;
    public LocalDateTime lastFiredAt;
    /** claude | openai | regex ... - kto wygenerowal */
    public String source;

    /** on: null = bez zmiany; value: jasnosc % albo temperatura C, null = bez zmiany. */
    public record Action(String deviceId, Boolean on, Integer value) {
    }
}
