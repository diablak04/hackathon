package com.smarthub.backend.automation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Zapis automatyzacji w tabeli {@code automations} (V4). Akcje jako JSON. */
@Repository
public class AutomationRepository {

    private static final TypeReference<List<Automation.Action>> ACTIONS = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public AutomationRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(Automation a) {
        jdbc.update("""
                        INSERT INTO automations (id, summary, command, owner_id, owner_name, trigger_type, at_time,
                            delay_seconds, temp_op, temp_value, temp_room, repeat_mode, actions, status, next_fire,
                            created_at, last_fired_at, source)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                a.id, cut(a.summary, 300), cut(a.command, 500), a.ownerId, cut(a.ownerName, 60), a.triggerType, a.time,
                a.delaySeconds, a.tempOp, a.tempValue, cut(a.tempRoom, 40), a.repeat, json.writeValueAsString(a.actions), a.status, a.nextFire, a.createdAt,
                a.lastFiredAt, cut(a.source, 30));
    }

    /** Zapisuje to, co sie zmienia w trakcie zycia automatyzacji. */
    public void updateState(Automation a) {
        jdbc.update("UPDATE automations SET status = ?, next_fire = ?, last_fired_at = ? WHERE id = ?",
                a.status, a.nextFire, a.lastFiredAt, a.id);
    }

    /** Aktywne + ostatnie zakonczone (do listy). */
    public List<Automation> loadRecent(int finishedLimit) {
        List<Automation> out = new java.util.ArrayList<>(
                jdbc.query("SELECT * FROM automations WHERE status = 'active'", mapper()));
        out.addAll(jdbc.query("""
                SELECT * FROM automations WHERE status <> 'active'
                ORDER BY COALESCE(last_fired_at, created_at) DESC LIMIT ?""", mapper(), finishedLimit));
        return out;
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM automations");
    }

    private RowMapper<Automation> mapper() {
        return (rs, i) -> {
            Automation a = new Automation();
            a.id = rs.getString("id");
            a.summary = rs.getString("summary");
            a.command = rs.getString("command");
            a.ownerId = rs.getObject("owner_id", UUID.class);
            a.ownerName = rs.getString("owner_name");
            a.triggerType = rs.getString("trigger_type");
            a.time = rs.getString("at_time");
            a.delaySeconds = (Integer) rs.getObject("delay_seconds");
            a.tempOp = rs.getString("temp_op");
            Object tv = rs.getObject("temp_value");
            a.tempValue = tv == null ? null : ((Number) tv).doubleValue();
            a.tempRoom = rs.getString("temp_room");
            a.repeat = rs.getString("repeat_mode");
            a.actions = new java.util.ArrayList<>(json.readValue(rs.getString("actions"), ACTIONS));
            a.status = rs.getString("status");
            a.nextFire = ts(rs, "next_fire");
            a.createdAt = ts(rs, "created_at");
            a.lastFiredAt = ts(rs, "last_fired_at");
            a.source = rs.getString("source");
            return a;
        };
    }

    private static LocalDateTime ts(ResultSet rs, String col) throws SQLException {
        return rs.getObject(col, LocalDateTime.class);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
