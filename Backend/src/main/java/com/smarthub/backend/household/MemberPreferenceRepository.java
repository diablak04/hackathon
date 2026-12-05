package com.smarthub.backend.household;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemberPreferenceRepository extends JpaRepository<MemberPreference, UUID> {
    List<MemberPreference> findByMemberIdOrderByKeyAsc(UUID memberId);

    Optional<MemberPreference> findByMemberIdAndKey(UUID memberId, String key);
}
