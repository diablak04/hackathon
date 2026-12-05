package com.smarthub.backend.household;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Co osoba lubi (zmienia sama): preferred_temp=21, radio=chill. */
@Entity
@Table(name = "member_preferences")
@Getter
@Setter
@NoArgsConstructor
public class MemberPreference {

    @Id
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "pref_key", nullable = false, length = 60)
    private String key;

    @Column(name = "pref_value", nullable = false, length = 255)
    private String value;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
