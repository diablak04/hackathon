package com.smarthub.backend.household;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MemberRepository extends JpaRepository<HouseholdMember, UUID> {
    List<HouseholdMember> findAllByActiveTrueOrderByCreatedAtAsc();

    long countBySystemAccountFalse();

    boolean existsByRole(Role role);
}
