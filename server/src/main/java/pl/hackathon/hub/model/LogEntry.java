package pl.hackathon.hub.model;

/** Wpis na osi czasu: co sie stalo, kiedy i dlaczego. */
public class LogEntry {
    /** Czas domu (ISO). */
    public String time;
    /** command, rule, device, system */
    public String kind;
    public String text;

    public LogEntry() {}

    public LogEntry(String time, String kind, String text) {
        this.time = time;
        this.kind = kind;
        this.text = text;
    }
}
