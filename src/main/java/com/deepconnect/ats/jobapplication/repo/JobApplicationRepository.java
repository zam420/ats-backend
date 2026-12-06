package com.deepconnect.ats.jobapplication.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import com.deepconnect.ats.jobapplication.interfaces.PositionCount;

import com.deepconnect.ats.jobapplication.model.JobApplication;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long>, JpaSpecificationExecutor<JobApplication> {

    interface PositionApplicationDate {
        Long getJobPositionId();
        LocalDateTime getAppliedAt();
    }

    @Override
    @EntityGraph(attributePaths = {"jobPosition", "jobPosition.tenant"})
    Page<JobApplication> findAll(Specification<JobApplication> specification, Pageable pageable);

    boolean existsByJobPositionIdAndEmail(Long jobPositionId, String email);

    @Query("select a.jobPositionId as jobPositionId, min(a.createdAt) as appliedAt from JobApplication a "
            + "where a.candidateUserId = :candidateUserId and a.jobPositionId in :positionIds "
            + "group by a.jobPositionId")
    List<PositionApplicationDate> findApplicationDates(@Param("candidateUserId") Long candidateUserId,
            @Param("positionIds") Collection<Long> positionIds);

    @Modifying
    @Query("update JobApplication a set a.candidateUserId = :userId "
            + "where a.candidateUserId is null and lower(a.email) = lower(:email)")
    int claimGuestApplications(@Param("userId") Long userId, @Param("email") String email);

    boolean existsByRecruitmentPipelineStageAndClosedFalse(Long stageId);

    List<JobApplication> findByJobPositionPublicId(String jobPositionPublicId);

    List<JobApplication> findByJobPositionIdOrderByCreatedAtDesc(Long jobPositionId);

    List<JobApplication> findByJobPositionIdIn(Collection<Long> jobPositionIds);

    Optional<JobApplication> findByPublicIdAndJobPositionId(String publicId, Long jobPositionId);

    @Query("select a from JobApplication a join fetch a.jobPosition j "
            + "where a.publicId = :publicId and j.tenantId = :tenantId and j.deactivated = false")
    Optional<JobApplication> findForCandidateDetail(@Param("publicId") String publicId, @Param("tenantId") Long tenantId);

    @Query("select j.publicId from JobApplication a join a.jobPosition j "
            + "where a.publicId = :publicId and j.tenantId = :tenantId and j.deactivated = false")
    Optional<String> findJobPublicIdForCandidate(@Param("publicId") String publicId, @Param("tenantId") Long tenantId);

    @Modifying
    @Query("update JobApplication a set a.recruitmentPipelineStage = null "
            + "where a.closed = true and a.recruitmentPipelineStage in :stageIds")
    void clearClosedStages(@Param("stageIds") Collection<Long> stageIds);

    @Query("select a.jobPositionId as jobPositionId, count(a) as applicationCount from JobApplication a "
            + "where a.jobPositionId in :ids group by a.jobPositionId")
    List<PositionCount> countForPositions(@Param("ids") Collection<Long> ids);
}
