package com.smarthub.backend.household;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PermissionGrantRepository extends JpaRepository<PermissionGrant, UUID> {
    Optional<PermissionGrant> findFirstByMemberIdAndPermissionAndValidUntilAfterOrderByValidUntilDesc(
            UUID memberId, Permission permission, OffsetDateTime now);

    List<PermissionGrant> findByMemberIdAndValidUntilAfterOrderByValidUntilAsc(UUID memberId, OffsetDateTime now);
}
