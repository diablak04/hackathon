package com.smarthub.backend.household;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Jednorazowa zgoda rodzica, np. "telewizja dzis do 21:00" (docelowo potwierdzana PIN-em). */
@Entity
@Table(name = "permission_grants")
@Getter
@Setter
@NoArgsConstructor
public class PermissionGrant {

    @Id
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Permission permission;

    @Column(name = "granted_by")
    private UUID grantedBy;

    @Column(name = "valid_until", nullable = false)
    private OffsetDateTime validUntil;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
