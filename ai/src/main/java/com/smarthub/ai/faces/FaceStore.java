package com.smarthub.ai.faces;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Domownicy i wektory cech ich twarzy (embeddingi z biblioteki Human). Zdjec nie przechowujemy.
 * Zapis do pliku data/faces.json; przy laczeniu z Backend/ - tabela w Postgresie.
 */
@Component
public class FaceStore {
    private static final Logger log = LoggerFactory.getLogger(FaceStore.class);
    static final int MAX_FACES = 10;

    public static class Member {
        public String id;
        public String name;
        /** dorosly | dziecko */
        public String role;
        public List<List<Double>> faces = new ArrayList<>();
    }

    /** Bez wektorow - do list w UI. */
    public record MemberInfo(String id, String name, String role, int faceCount) {
    }

    private final ObjectMapper json;
    private final Path file;
    private final List<Member> members = new ArrayList<>();

    public FaceStore(ObjectMapper json, @Value("${hub.data-dir:data}") String dataDir) {
        this.json = json;
        this.file = Path.of(dataDir, "faces.json");
        try {
            if (Files.exists(file)) members.addAll(json.readValue(file.toFile(), new TypeReference<List<Member>>() {}));
            log.info("Domownicy: {} (plik {})", members.size(), file.toAbsolutePath());
        } catch (Exception e) {
            log.warn("Nie udalo sie wczytac {}: {}", file, e.getMessage());
        }
    }

    public synchronized List<MemberInfo> members() {
        return members.stream().map(m -> new MemberInfo(m.id, m.name, m.role, m.faces.size())).toList();
    }

    /** Wszyscy z wektorami - frontend porownuje je z obrazem z kamery. */
    public synchronized List<Member> all() {
        return members.stream().map(m -> {
            Member c = new Member();
            c.id = m.id;
            c.name = m.name;
            c.role = m.role;
            c.faces = new ArrayList<>(m.faces);
            return c;
        }).toList();
    }

    public synchronized Optional<Member> byId(String id) {
        return members.stream().filter(m -> m.id.equals(id)).findFirst();
    }

    public synchronized MemberInfo add(String name, String role) {
        Member m = new Member();
        m.id = UUID.randomUUID().toString().substring(0, 8);
        m.name = name.trim();
        m.role = "dziecko".equalsIgnoreCase(role) ? "dziecko" : "dorosly";
        members.add(m);
        save();
        return new MemberInfo(m.id, m.name, m.role, 0);
    }

    public synchronized boolean remove(String id) {
        boolean r = members.removeIf(m -> m.id.equals(id));
        if (r) save();
        return r;
    }

    public synchronized boolean addFace(String id, List<Double> embedding) {
        Optional<Member> m = byId(id);
        if (m.isEmpty()) return false;
        m.get().faces.add(embedding);
        while (m.get().faces.size() > MAX_FACES) m.get().faces.remove(0);
        save();
        return true;
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            json.writeValue(file.toFile(), members);
        } catch (Exception e) {
            log.warn("Nie udalo sie zapisac {}: {}", file, e.getMessage());
        }
    }
}
