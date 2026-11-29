package com.deepconnect.ats.candidatepipeline.repo;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;

public interface CandidateEvaluationRoundRepository extends JpaRepository<CandidateEvaluationRound, Long> {
    @Query("select r, a from CandidateEvaluationRound r, JobApplication a join fetch a.jobPosition j "
            + "where r.jobApplicationId = a.id and j.tenantId = :tenantId "
            + "and j.deactivated = false and r.scheduledAt is not null")
    List<Object[]> findScheduledForTenant(@Param("tenantId") Long tenantId);
    List<CandidateEvaluationRound> findByJobApplicationIdOrderByOrderAsc(Long jobApplicationId);
    List<CandidateEvaluationRound> findByJobApplicationIdInOrderByOrderAsc(Collection<Long> jobApplicationIds);

    Optional<CandidateEvaluationRound> findByPublicIdAndJobApplicationId(String publicId, Long jobApplicationId);
}
