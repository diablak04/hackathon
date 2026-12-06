package com.smarthub.backend.household;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Odcisk twarzy (wektor z modelu rozpoznawania). Dane biometryczne - nigdy nie wysylamy ich do przegladarki. */
@Entity
@Table(name = "face_embeddings")
@Getter
@Setter
@NoArgsConstructor
public class FaceEmbedding {

    /** Model, z ktorego pochodza odciski (Human 3.3.6 / faceres). Inny model = odciski nieporownywalne. */
    public static final String DEFAULT_MODEL = "human-3.3.6";

    @Id
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(nullable = false)
    private byte[] embedding;

    @Column(nullable = false)
    private int dims;

    @Column(nullable = false, length = 40)
    private String model;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public float[] vector() {
        ByteBuffer buf = ByteBuffer.wrap(embedding).order(ByteOrder.LITTLE_ENDIAN);
        float[] v = new float[dims];
        for (int i = 0; i < dims; i++) v[i] = buf.getFloat();
        return v;
    }

    public void setVector(float[] v) {
        ByteBuffer buf = ByteBuffer.allocate(v.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : v) buf.putFloat(f);
        this.embedding = buf.array();
        this.dims = v.length;
    }
}
