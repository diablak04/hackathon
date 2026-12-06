package com.smarthub.backend.household;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface FaceEmbeddingRepository extends JpaRepository<FaceEmbedding, UUID> {
    long countByMemberId(UUID memberId);

    List<FaceEmbedding> findByMemberIdOrderByCreatedAtAsc(UUID memberId);

    /** Odciski aktywnych domownikow z danego modelu - do rozpoznawania. */
    @Query("select f from FaceEmbedding f where f.model = :model and f.memberId in "
            + "(select m.id from HouseholdMember m where m.active = true)")
    List<FaceEmbedding> findAllForMatching(String model);
}
