package pl.hackathon.hub.model;

import java.util.ArrayList;
import java.util.List;

/** Caly zapisywany stan domu. */
public class HomeData {
    public List<Device> devices = new ArrayList<>();
    public List<Member> members = new ArrayList<>();
    public List<Rule> rules = new ArrayList<>();
    public List<LogEntry> log = new ArrayList<>();
}
