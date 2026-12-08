package com.deepconnect.ats.dashboard.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.dashboard.dto.DashboardRes;
import com.deepconnect.ats.dashboard.enums.DashboardScope;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.dashboard.repo.DashboardRepository;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final DashboardRepository repository;
    private final LocalizationService localization;

    @Transactional(readOnly = true)
    public DashboardRes getDashboard(StatisticsPeriod period) {
        var loggedInUser = AuthService.getLoggedInUser();
        if(loggedInUser.hasPermission(PermissionType.DASHBOARD_HRA)) {
            return dashboard(period, DashboardScope.HRA);
        }
        else if(loggedInUser.hasPermission(PermissionType.DASHBOARD_RECRUITER)) {
            return dashboard(period, DashboardScope.RECRUITER);
        }
        else if(loggedInUser.hasPermission(PermissionType.DASHBOARD_HIRING_MANAGER)) {
            return dashboard(period, DashboardScope.HIRING_MANAGER);
        }
        throw new InternalServerException("User does not have permission to access any dashboard scope");
    }

    private DashboardRes dashboard(StatisticsPeriod period, DashboardScope scope) {
        Long tenantId = AuthService.getLoggedInTenantId();
        if (tenantId == null) throw new InternalServerException("Dashboard requires a tenant");
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = period.start(now);
        LocalDateTime end = period.endExclusive(now);
        LocalDateTime previousStart = period.start(start.minusNanos(1));
        var instantStart = start.atZone(ZoneId.systemDefault()).toInstant();
        var instantEnd = end.atZone(ZoneId.systemDefault()).toInstant();
        var user = AuthService.getLoggedInUser();
        if (user.getUserId() == null || user.getPublicId() == null || user.getPublicId().isBlank())
            throw new InternalServerException("Dashboard requires a user identity");
        var userId = user.getUserId();
        var userPublicId = user.getPublicId();
        var queryScope = scope.name();
        var newJobs = new DashboardRes.Change(repository.countPublished(tenantId, queryScope, userId, userPublicId, start, end),
                repository.countPublished(tenantId, queryScope, userId, userPublicId, previousStart, start));
        var closedJobs = new DashboardRes.Change(repository.countClosedJobs(tenantId, queryScope, userId, userPublicId, start, end),
                repository.countClosedJobs(tenantId, queryScope, userId, userPublicId, previousStart, start));
        var newCandidates = new DashboardRes.Change(repository.countNewApplications(tenantId, queryScope, userId, userPublicId, start, end),
                repository.countNewApplications(tenantId, queryScope, userId, userPublicId, previousStart, start));

        Map<RecruitmentPipelineRoundType, Long> stageCounts = new EnumMap<>(RecruitmentPipelineRoundType.class);
        for (var entry : repository.countOpenApplicationsByStage(tenantId, queryScope, userId, userPublicId)) {
            if (entry.getType() == null) throw new InternalServerException("Application references a missing pipeline stage");
            stageCounts.put(entry.getType(), entry.getTotal());
        }
        long activeApplications = stageCounts.entrySet().stream()
                .filter(entry -> entry.getKey() != RecruitmentPipelineRoundType.ONBOARDED)
                .mapToLong(Map.Entry::getValue).sum();
        var stages = Arrays.stream(RecruitmentPipelineRoundType.values())
                .filter(type -> !type.getIsCustom())
                .map(type -> new DashboardRes.Stage(localization.getLocalizedString(type.getKey()),
                        type == RecruitmentPipelineRoundType.ONBOARDED ? 0L : stageCounts.getOrDefault(type, 0L)))
                .toList();
        Map<JobApplicationCloseType, Long> closed = new EnumMap<>(JobApplicationCloseType.class);
        for (var entry : repository.countClosedApplications(tenantId, queryScope, userId, userPublicId, start, end)) {
            if (entry.getType() == null) throw new InternalServerException("Closed application is missing its close type");
            closed.put(entry.getType(), entry.getTotal());
        }
        Map<CandidateEvaluationStatus, Long> evaluationRounds = new EnumMap<>(CandidateEvaluationStatus.class);
        Map<CandidateEvaluationStatus, Long> myRounds = new EnumMap<>(CandidateEvaluationStatus.class);
        for (var entry : repository.countEvaluationRounds(tenantId, queryScope, userId, userPublicId, instantStart, instantEnd)) {
            evaluationRounds.put(entry.getStatus(), entry.getTotal());
            myRounds.put(entry.getStatus(), entry.getMine());
        }
        var evaluationCounts = new DashboardRes.EvaluationCounts(
                repository.countCompletedEvaluations(tenantId, queryScope, userId, userPublicId, instantStart, instantEnd),
                evaluationRounds.getOrDefault(CandidateEvaluationStatus.PENDING, 0L),
                evaluationRounds.getOrDefault(CandidateEvaluationStatus.SCHEDULED, 0L),
                evaluationRounds.getOrDefault(CandidateEvaluationStatus.AWAITING_FEEDBACK, 0L),
                repository.countPendingDecisions(tenantId, queryScope, userId, userPublicId, instantStart, instantEnd));
        var myInterviewCounts = new DashboardRes.EvaluationCounts(
                repository.countMySubmittedFeedback(tenantId, userPublicId, instantStart, instantEnd),
                myRounds.getOrDefault(CandidateEvaluationStatus.PENDING, 0L),
                myRounds.getOrDefault(CandidateEvaluationStatus.SCHEDULED, 0L),
                myRounds.getOrDefault(CandidateEvaluationStatus.AWAITING_FEEDBACK, 0L),
                repository.countMyPendingDecisions(tenantId, userId, instantStart, instantEnd));
        return new DashboardRes(newJobs, repository.countActiveJobs(tenantId, queryScope, userId, userPublicId), closedJobs, newCandidates,
                activeApplications, stages, closed.getOrDefault(JobApplicationCloseType.REJECTED, 0L),
                closed.getOrDefault(JobApplicationCloseType.OFFER_CANCELLED, 0L),
                closed.getOrDefault(JobApplicationCloseType.NOT_JOINED, 0L),
                repository.countOnboarded(tenantId, queryScope, userId, userPublicId, start, end), evaluationCounts, myInterviewCounts);
    }
}
