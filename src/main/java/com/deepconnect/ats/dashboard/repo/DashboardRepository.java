package com.deepconnect.ats.dashboard.repo;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;

public interface DashboardRepository extends JpaRepository<JobPosition, Long> {
    interface StageCount {
        RecruitmentPipelineRoundType getType();
        long getTotal();
    }

    interface ClosedCount {
        JobApplicationCloseType getType();
        long getTotal();
    }

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.status = com.deepconnect.ats.job.enums.JobStatus.OPEN")
    long countActiveJobs(@Param("tenantId") Long tenantId);

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.publishedAt >= :start and j.publishedAt < :end")
    long countPublished(@Param("tenantId") Long tenantId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(j) from JobPosition j where j.tenantId = :tenantId and j.closedAt >= :start and j.closedAt < :end")
    long countClosedJobs(@Param("tenantId") Long tenantId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(a) from JobApplication a join a.jobPosition j where j.tenantId = :tenantId and a.createdAt >= :start and a.createdAt < :end")
    long countNewApplications(@Param("tenantId") Long tenantId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select s.roundType as type, count(a) as total from JobApplication a join a.jobPosition j "
            + "left join JobRecruitmentPipelineRound s on s.id = a.recruitmentPipelineStage and s.jobPositionId = j.id "
            + "where j.tenantId = :tenantId and a.closed = false group by s.roundType")
    List<StageCount> countOpenApplicationsByStage(@Param("tenantId") Long tenantId);

    @Query("select a.applicationCloseType as type, count(a) as total from JobApplication a join a.jobPosition j "
            + "where j.tenantId = :tenantId and a.closed = true and a.closedAt >= :start and a.closedAt < :end "
            + "group by a.applicationCloseType")
    List<ClosedCount> countClosedApplications(@Param("tenantId") Long tenantId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select count(a) from JobApplication a join a.jobPosition j "
            + "join JobRecruitmentPipelineRound s on s.id = a.recruitmentPipelineStage and s.jobPositionId = j.id "
            + "where j.tenantId = :tenantId and a.closed = false "
            + "and s.roundType = com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType.ONBOARDED "
            + "and a.onBoardedDateTime >= :start and a.onBoardedDateTime < :end")
    long countOnboarded(@Param("tenantId") Long tenantId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
