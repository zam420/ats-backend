package com.deepconnect.ats.dashboard.repo;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;

public interface DashboardRepository extends JpaRepository<JobPosition, Long> {
    String JOB_MATCH = "(j.ownerId = :userId or function('ats_json_member', j.recruiters, :userPublicId) = 1)";
    String JOB_SCOPE = "(:recruiterOnly = false or " + JOB_MATCH + ")";

    interface StageCount {
        RecruitmentPipelineRoundType getType();
        long getTotal();
    }

    interface ClosedCount {
        JobApplicationCloseType getType();
        long getTotal();
    }

    interface EvaluationRoundCount {
        CandidateEvaluationStatus getStatus();
        long getTotal();
        long getMine();
    }

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.status = com.deepconnect.ats.job.enums.JobStatus.OPEN and " + JOB_SCOPE)
    long countActiveJobs(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId);

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.publishedAt >= :start and j.publishedAt < :end and " + JOB_SCOPE)
    long countPublished(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.closedAt >= :start and j.closedAt < :end and " + JOB_SCOPE)
    long countClosedJobs(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(a) from JobApplication a join a.jobPosition j where j.tenantId = :tenantId and a.createdAt >= :start and a.createdAt < :end and " + JOB_SCOPE)
    long countNewApplications(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select s.roundType as type, count(a) as total from JobApplication a join a.jobPosition j "
            + "left join JobRecruitmentPipelineRound s on s.id = a.recruitmentPipelineStage and s.jobPositionId = j.id "
            + "where j.tenantId = :tenantId and a.closed = false and " + JOB_SCOPE + " group by s.roundType")
    List<StageCount> countOpenApplicationsByStage(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId);

    @Query("select a.applicationCloseType as type, count(a) as total from JobApplication a join a.jobPosition j "
            + "where j.tenantId = :tenantId and a.closed = true and a.closedAt >= :start and a.closedAt < :end "
            + "and " + JOB_SCOPE + " group by a.applicationCloseType")
    List<ClosedCount> countClosedApplications(@Param("tenantId") Long tenantId,
            @Param("recruiterOnly") boolean recruiterOnly, @Param("userId") Long userId, @Param("userPublicId") String userPublicId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(a) from JobApplication a join a.jobPosition j "
            + "join JobRecruitmentPipelineRound s on s.id = a.recruitmentPipelineStage and s.jobPositionId = j.id "
            + "where j.tenantId = :tenantId and a.closed = false "
            + "and s.roundType = com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType.ONBOARDED "
            + "and a.onBoardedDateTime >= :start and a.onBoardedDateTime < :end and " + JOB_SCOPE)
    long countOnboarded(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(a) from JobApplication a join a.jobPosition j where j.tenantId = :tenantId "
            + "and a.evaluationsCompleted = true and a.evaluationsCompletedAt >= :start and a.evaluationsCompletedAt < :end and " + JOB_SCOPE)
    long countCompletedEvaluations(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") Instant start, @Param("end") Instant end);

    @Query("select count(a) from JobApplication a join a.jobPosition j where j.tenantId = :tenantId "
            + "and a.evaluationDecisionPending = true and a.evaluationsCompletedAt >= :start and a.evaluationsCompletedAt < :end and " + JOB_SCOPE)
    long countPendingDecisions(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId, @Param("start") Instant start, @Param("end") Instant end);

    @Query("select count(a) from JobApplication a join a.jobPosition j where j.tenantId = :tenantId "
            + "and a.evaluationDecisionPending = true and a.evaluationDecisionPendingOnUserId = :userId "
            + "and a.evaluationsCompletedAt >= :start and a.evaluationsCompletedAt < :end")
    long countMyPendingDecisions(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
            @Param("start") Instant start, @Param("end") Instant end);

    @Query("select count(f) from CandidateEvaluationFeedback f, CandidateEvaluationRound r, JobApplication a join a.jobPosition j "
            + "where f.candidateEvaluationRoundId = r.id and r.jobApplicationId = a.id and j.tenantId = :tenantId "
            + "and f.submitted = true and f.interviewerId = :userPublicId and f.submittedAt >= :start and f.submittedAt < :end")
    long countMySubmittedFeedback(@Param("tenantId") Long tenantId, @Param("userPublicId") String userPublicId,
            @Param("start") Instant start, @Param("end") Instant end);

    @Query("select r.status as status, "
            + "case when r.status = com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus.PENDING "
            + "then count(distinct case when " + JOB_SCOPE + " then r.jobApplicationId else null end) "
            + "else sum(case when " + JOB_SCOPE + " then 1 else 0 end) end as total, "
            + "case when r.status = com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus.PENDING "
            + "then count(distinct case when " + JOB_MATCH + " "
            + "then r.jobApplicationId else null end) "
            + "else sum(case when function('ats_json_member', r.interviewers, :userPublicId) = 1 then 1 else 0 end) end as mine "
            + "from CandidateEvaluationRound r, JobApplication a join a.jobPosition j "
            + "where r.jobApplicationId = a.id and j.tenantId = :tenantId "
            + "and ((r.status in (com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus.PENDING, "
            + "com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus.AWAITING_FEEDBACK) "
            + "and r.statusChangedAt >= :start and r.statusChangedAt < :end) "
            + "or (r.status = com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus.SCHEDULED "
            + "and r.scheduledAt >= :start and r.scheduledAt < :end)) group by r.status")
    List<EvaluationRoundCount> countEvaluationRounds(@Param("tenantId") Long tenantId, @Param("recruiterOnly") boolean recruiterOnly,
            @Param("userId") Long userId, @Param("userPublicId") String userPublicId,
            @Param("start") Instant start, @Param("end") Instant end);
}
