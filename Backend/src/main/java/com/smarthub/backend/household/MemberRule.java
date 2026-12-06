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

/**
 * Zasada ustawiona przez rodzica (owner/admin). Klucze:
 * <ul>
 *   <li>{@code hours:WATCH_TV} = {@code 16:00-19:00} (kilka okien po przecinku, moze przechodzic przez polnoc)</li>
 *   <li>{@code deny:CONTROL_DEVICES} = {@code true}</li>
 * </ul>
 */
@Entity
@Table(name = "member_rules")
@Getter
@Setter
@NoArgsConstructor
public class MemberRule {

    @Id
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "rule_key", nullable = false, length = 60)
    private String key;

    @Column(name = "rule_value", nullable = false, length = 255)
    private String value;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
