package com.smarthub.backend.household;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemberRuleRepository extends JpaRepository<MemberRule, UUID> {
    List<MemberRule> findByMemberIdOrderByKeyAsc(UUID memberId);

    Optional<MemberRule> findByMemberIdAndKey(UUID memberId, String key);
}
