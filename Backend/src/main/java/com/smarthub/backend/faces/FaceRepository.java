package com.smarthub.backend.faces;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/** Domownicy i wektory cech ich twarzy (rozpoznawanie odbywa sie na tablecie, tu tylko baza). */
@Repository
@RequiredArgsConstructor
public class FaceRepository {
    /** Ile ujec twarzy trzymamy na osobe (najnowsze). */
    static final int MAX_FACES = 10;

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    public record Member(UUID id, String name, String role, int faceCount) {
    }

    /** Dla frontendu: kto + jego wektory, do porownania z kamera. */
    public record FaceRecord(UUID memberId, String name, String role, List<List<Double>> faces) {
    }

    public List<Member> members() {
        return jdbc.sql("""
                        SELECT m.id, m.name, m.role, COUNT(f.id) AS face_count
                        FROM household_members m LEFT JOIN member_faces f ON f.member_id = m.id
                        GROUP BY m.id, m.name, m.role, m.created_at ORDER BY m.created_at""")
                .query((rs, i) -> new Member(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getString("role"), rs.getInt("face_count")))
                .list();
    }

    public Member addMember(String name, String role) {
        UUID id = UUID.randomUUID();
        String r = "dziecko".equalsIgnoreCase(role) ? "dziecko" : "dorosly";
        jdbc.sql("INSERT INTO household_members (id, name, role) VALUES (?, ?, ?)")
                .params(id, name.trim(), r).update();
        return new Member(id, name.trim(), r, 0);
    }

    public boolean removeMember(UUID id) {
        jdbc.sql("DELETE FROM member_faces WHERE member_id = ?").param(id).update();
        return jdbc.sql("DELETE FROM household_members WHERE id = ?").param(id).update() > 0;
    }

    public boolean addFace(UUID memberId, List<Double> embedding) {
        Integer exists = jdbc.sql("SELECT COUNT(*) FROM household_members WHERE id = ?").param(memberId)
                .query(Integer.class).single();
        if (exists == 0) return false;
        jdbc.sql("INSERT INTO member_faces (id, member_id, embedding) VALUES (?, ?, ?)")
                .params(UUID.randomUUID(), memberId, json.writeValueAsString(embedding)).update();
        // zostaw tylko najnowsze MAX_FACES ujec
        List<UUID> ids = jdbc.sql("SELECT id FROM member_faces WHERE member_id = ? ORDER BY created_at DESC")
                .param(memberId).query(UUID.class).list();
        for (int i = MAX_FACES; i < ids.size(); i++) {
            jdbc.sql("DELETE FROM member_faces WHERE id = ?").param(ids.get(i)).update();
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    public List<FaceRecord> faces() {
        Map<UUID, FaceRecord> out = new LinkedHashMap<>();
        for (Member m : members()) out.put(m.id(), new FaceRecord(m.id(), m.name(), m.role(), new ArrayList<>()));
        jdbc.sql("SELECT member_id, embedding FROM member_faces").query((rs, i) -> {
            FaceRecord rec = out.get(rs.getObject("member_id", UUID.class));
            if (rec != null) rec.faces().add(json.readValue(rs.getString("embedding"), List.class));
            return null;
        }).list();
        return new ArrayList<>(out.values());
    }
}
