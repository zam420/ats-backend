package com.deepconnect.ats.candidatepipeline.service;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.candidate.dto.CandidateClosureRes;
import com.deepconnect.ats.candidate.dto.CandidateEvaluationSummary;
import com.deepconnect.ats.candidate.dto.CandidateEvaluationDirectoryRes;
import com.deepconnect.ats.candidate.dto.CandidatePipelineEvaluationRes;
import com.deepconnect.ats.candidate.dto.CandidateResBase;
import com.deepconnect.ats.candidatepipeline.dto.CandidatePipelineRes;
import com.deepconnect.ats.candidatepipeline.dto.CandidateDirectoryRes;
import com.deepconnect.ats.candidatepipeline.dto.CandidatePipelineStageRes;
import com.deepconnect.ats.candidatepipeline.dto.MoveCandidateReq;
import com.deepconnect.ats.candidatepipeline.dto.RejectCandidateReq;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.department.repo.DepartmentRepository;
import com.deepconnect.ats.job.dto.JobPositionCandidatePipelineRes;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobRecruitmentPipelineRound;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobEvaluationPlanRoundRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.service.JobPositionAccessService;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.model.User;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CandidatePipelineService {
    private final JobPositionRepository positions;
    private final JobRecruitmentPipelineRoundRepository stages;
    private final JobApplicationRepository applications;
    private final JobPositionAccessService access;
    private final CandidateEvaluationService evaluations;
    private final CandidateEvaluationRoundRepository evaluationRounds;
    private final JobEvaluationPlanRoundRepository evaluationPlans;
    private final UserRepository users;
    private final DepartmentRepository departments;

    @Transactional(readOnly = true)
    public List<JobPositionCandidatePipelineRes> jobs() {
        var user = AuthService.getLoggedInUser();
        List<JobPosition> jobs = accessibleJobs(user);
        return JobPositionCandidatePipelineRes.from(jobs.stream()
                .filter(job -> job.getStatus() != JobStatus.DRAFT).toList());
    }

    @Transactional(readOnly = true)
    public List<CandidateDirectoryRes> candidates() {
        var user = AuthService.getLoggedInUser();
        List<JobPosition> jobs = accessibleJobs(user);
        if (jobs.isEmpty()) return List.of();
        Map<Long, JobPosition> jobsById = jobs.stream().collect(Collectors.toMap(JobPosition::getId, job -> job));
        Map<Long, String> departmentNames = departmentNames(jobs, user.getTenantId());
        var ids = jobsById.keySet();
        Map<Long, JobRecruitmentPipelineRound> stagesById = stages.findByJobPositionIdIn(ids).stream()
                .collect(Collectors.toMap(JobRecruitmentPipelineRound::getId, stage -> stage));
        return applications.findByJobPositionIdIn(ids).stream().map(application -> {
            JobPosition job = jobsById.get(application.getJobPositionId());
            JobRecruitmentPipelineRound stage = stagesById.get(application.getRecruitmentPipelineStage());
            if (!application.isClosed() && (stage == null || !job.getId().equals(stage.getJobPositionId())))
                throw new InternalServerException("Application references a missing pipeline stage");
            String firstName = application.getPreferredName() == null || application.getPreferredName().isBlank()
                    ? application.getFirstName() : application.getPreferredName();
            String departmentName = job.getDepartmentId() == null ? null : departmentNames.get(job.getDepartmentId());
            if (job.getDepartmentId() != null && departmentName == null)
                throw new InternalServerException("Job references a missing department");
            return new CandidateDirectoryRes(application.getPublicId(), job.getPublicId(), firstName + " " + application.getLastName(),
                    application.getEmail(), application.getCountryCode() + " " + application.getPhoneNumber(),
                    application.getCurrentLocation(), application.getResumeName(), job.getTitle(), job.getStatus(),
                    departmentName, application.getCreatedAt(), application.isClosed(), stage == null ? null : stage.getName(),
                    stage == null ? null : stage.getRoundType().name(), application.getClosedAtStageName(),
                    application.getClosedAtStageType(), application.getClosedReason(), application.getConsiderForOtherOpenings());
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<CandidateEvaluationDirectoryRes> evaluationDirectory() {
        var user = AuthService.getLoggedInUser();
        List<JobPosition> jobs = accessibleJobs(user);
        if (jobs.isEmpty()) return List.of();
        Map<Long, JobPosition> jobsById = jobs.stream().collect(Collectors.toMap(JobPosition::getId, job -> job));
        List<JobApplication> candidates = applications.findByJobPositionIdIn(jobsById.keySet()).stream()
                .filter(JobApplication::isEvaluationsInitialized)
                .toList();
        if (candidates.isEmpty()) return List.of();
        Map<Long, String> departmentNames = departmentNames(jobs, user.getTenantId());
        Map<Long, JobRecruitmentPipelineRound> stagesById = stages.findByJobPositionIdIn(jobsById.keySet()).stream()
                .collect(Collectors.toMap(JobRecruitmentPipelineRound::getId, stage -> stage));
        List<Long> candidateIds = candidates.stream().map(JobApplication::getId).toList();
        Map<Long, List<CandidateEvaluationRound>> roundsByCandidate = evaluationRounds
                .findByJobApplicationIdInOrderByOrderAsc(candidateIds).stream()
                .collect(Collectors.groupingBy(CandidateEvaluationRound::getJobApplicationId));
        Set<String> interviewerIds = roundsByCandidate.values().stream().flatMap(List::stream)
                .filter(round -> round.getInterviewers() != null).flatMap(round -> round.getInterviewers().stream())
                .collect(Collectors.toSet());
        Map<String, String> interviewerNames = interviewerIds.isEmpty() ? Map.of()
                : users.findByTenantIdAndPublicIdIn(user.getTenantId(), interviewerIds).stream()
                        .collect(Collectors.toMap(User::getPublicId, interviewer ->
                                interviewer.getName().isBlank() ? interviewer.getPublicId() : interviewer.getName()));
        Instant now = Instant.now();
        return candidates.stream().map(application -> {
            JobPosition job = jobsById.get(application.getJobPositionId());
            JobRecruitmentPipelineRound stage = stagesById.get(application.getRecruitmentPipelineStage());
            if (stage != null && !job.getId().equals(stage.getJobPositionId()))
                throw new InternalServerException("Application references another job's pipeline stage");
            if (!application.isClosed() && stage == null)
                throw new InternalServerException("Application references a missing pipeline stage");
            String department = job.getDepartmentId() == null ? null : departmentNames.get(job.getDepartmentId());
            if (job.getDepartmentId() != null && department == null)
                throw new InternalServerException("Job references a missing department");
            CandidateEvaluationRound round = CandidateEvaluationWorkflow.displayedRound(application,
                    roundsByCandidate.getOrDefault(application.getId(), List.of()));
            CandidateEvaluationStatus status = round == null ? null : round.getStatus();
            if (!application.isClosed() && stage != null && stage.getRoundType() == RecruitmentPipelineRoundType.EVALUATING
                    && CandidateEvaluationWorkflow.shouldAdvanceScheduledRound(application, round, now))
                status = CandidateEvaluationStatus.AWAITING_FEEDBACK;
            return new CandidateEvaluationDirectoryRes(application, job, department,
                    stage == null ? application.getClosedAtStageName() : stage.getName(),
                    stage == null ? application.getClosedAtStageType() : stage.getRoundType().name(), round,
                    interviewerNames, status, application.isClosed()
                            && application.getApplicationCloseType() == JobApplicationCloseType.REJECTED);
        }).toList();
    }

    private List<JobPosition> accessibleJobs(LoggedInUserDetails user) {
        return access.isUserInJobPositionAdminRole(user)
                ? positions.findAllForTenantAdminAsList(user.getTenantId())
                : positions.findAllForTenantNonAdminAsList(user.getTenantId(), user.getUserId(), user.getPublicId());
    }

    private Map<Long, String> departmentNames(List<JobPosition> jobs, Long tenantId) {
        Set<Long> ids = jobs.stream().map(JobPosition::getDepartmentId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of() : departments.findByTenantIdAndIdIn(tenantId, ids).stream()
                .collect(Collectors.toMap(Department::getId, Department::getName));
    }

    @Transactional
    public CandidatePipelineRes board(String jobId) {
        JobPosition job = positions.findForUpdate(jobId, AuthService.getLoggedInTenantId())
                .orElseThrow(() -> new InternalServerException("Job position not found"));
        access.assertReadAccess(AuthService.getLoggedInUser(), job);
        List<JobRecruitmentPipelineRound> rounds = stages.findByJobPositionIdOrderByOrderAsc(job.getId());
        List<JobApplication> candidates = applications.findByJobPositionIdOrderByCreatedAtDesc(job.getId());
        Set<Long> evaluationStageIds = rounds.stream()
                .filter(round -> round.getRoundType() == RecruitmentPipelineRoundType.EVALUATING)
                .map(JobRecruitmentPipelineRound::getId).collect(Collectors.toSet());
        List<Long> evaluatingIds = candidates.stream()
                .filter(JobApplication::isEvaluationsInitialized)
                .map(JobApplication::getId).toList();
        Map<Long, List<CandidateEvaluationRound>> evaluationsByCandidate = evaluatingIds.isEmpty() ? Map.of()
                : evaluationRounds.findByJobApplicationIdInOrderByOrderAsc(evaluatingIds).stream()
                    .collect(Collectors.groupingBy(CandidateEvaluationRound::getJobApplicationId));
        Set<String> interviewerIds = evaluationsByCandidate.values().stream().flatMap(List::stream)
                .filter(round -> round.getInterviewers() != null).flatMap(round -> round.getInterviewers().stream())
                .collect(Collectors.toSet());
        Map<String, String> interviewerNames = interviewerIds.isEmpty() ? Map.of()
                : users.findByTenantIdAndPublicIdIn(job.getTenantId(), interviewerIds).stream()
                    .collect(Collectors.toMap(User::getPublicId, user ->
                            user.getName().isBlank() ? user.getPublicId() : user.getName()));
        String jobOwner = evaluatingIds.isEmpty() || job.getOwnerId() == null ? null
                : users.findById(job.getOwnerId()).filter(owner -> job.getTenantId().equals(owner.getTenantId()))
                    .map(User::getName).orElse(null);
        Set<Long> decisionOwnerIds = candidates.stream().map(JobApplication::getEvaluationDecisionPendingOnUserId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> decisionOwnerNames = decisionOwnerIds.isEmpty() ? Map.of()
                : users.findByIdIn(decisionOwnerIds).stream().filter(user -> job.getTenantId().equals(user.getTenantId()))
                    .collect(Collectors.toMap(User::getId, User::getName));
        Map<Long, List<CandidateResBase>> candidatesByRecruitmentPipelineStage = new HashMap<>();
        Map<CandidateResBase, LocalDateTime> stageEntryTimes = new IdentityHashMap<>();
        Map<Long, JobRecruitmentPipelineRound> stageById = rounds.stream()
                .collect(Collectors.toMap(JobRecruitmentPipelineRound::getId, stage -> stage));
        List<CandidateClosureRes> rejected = new ArrayList<>();
        List<CandidateClosureRes> offerCancelled = new ArrayList<>();
        List<CandidateClosureRes> notJoined = new ArrayList<>();
        List<CandidatePipelineEvaluationRes> evaluationList = new ArrayList<>();

        for (JobRecruitmentPipelineRound round : rounds) 
                candidatesByRecruitmentPipelineStage.put(round.getId(), new ArrayList<>());

        int closedApplicationCount = 0;
        Instant now = Instant.now();
        for (JobApplication application : candidates) {
            CandidateResBase candidate = CandidateResBase.from(application);
            List<CandidateEvaluationRound> candidateRounds = application.isEvaluationsInitialized()
                    ? evaluationsByCandidate.getOrDefault(application.getId(), List.of()) : List.of();
            if (!application.isClosed() && application.isEvaluationsInitialized()) {
                if (evaluationStageIds.contains(application.getRecruitmentPipelineStage())) {
                    CandidateEvaluationRound advanced = CandidateEvaluationWorkflow.advanceScheduledRound(application, candidateRounds, now);
                    if (advanced != null) evaluationRounds.save(advanced);
                }
                Long decisionOwnerId = application.getEvaluationDecisionPendingOnUserId();
                String decisionOwner = decisionOwnerId == null ? application.getEvaluationDecisionPendingOnUserName()
                        : decisionOwnerNames.getOrDefault(decisionOwnerId, application.getEvaluationDecisionPendingOnUserName());
                candidate.setEvaluation(CandidateEvaluationSummary.from(application, candidateRounds, jobOwner, interviewerNames, decisionOwner));
            }
            if (application.isEvaluationsInitialized()) {
                JobRecruitmentPipelineRound currentStage = stageById.get(application.getRecruitmentPipelineStage());
                String stageName = currentStage == null ? application.getClosedAtStageName() : currentStage.getName();
                String stageType = currentStage == null ? application.getClosedAtStageType() : currentStage.getRoundType().name();
                evaluationList.add(new CandidatePipelineEvaluationRes(application, stageName, stageType,
                        CandidateEvaluationWorkflow.displayedRound(application, candidateRounds), interviewerNames));
            }
            if (application.isClosed()) {
                closedApplicationCount++;
                if (application.getApplicationCloseType() == null)
                    throw new InternalServerException("Closed application is missing its close type");
                switch (application.getApplicationCloseType()) {
                    case REJECTED -> {
                        if (application.getConsiderForOtherOpenings() == null)
                            throw new InternalServerException("Rejected application is missing its consideration preference");
                        rejected.add(CandidateClosureRes.from(application));
                    }
                    case OFFER_CANCELLED -> offerCancelled.add(CandidateClosureRes.from(application));
                    case NOT_JOINED -> notJoined.add(CandidateClosureRes.from(application));
                    default -> throw new InternalServerException("Unsupported application close type");
                }
                continue;
            }

            List<CandidateResBase> stageCandidates = candidatesByRecruitmentPipelineStage.get(application.getRecruitmentPipelineStage());
            if (stageCandidates == null) 
                throw new InternalServerException("Application references a missing pipeline stage");

            stageCandidates.add(candidate);
            stageEntryTimes.put(candidate, application.getStageEnteredAt() == null ? application.getCreatedAt() : application.getStageEnteredAt());
        }

        candidatesByRecruitmentPipelineStage.values().forEach(stageCandidates ->
                stageCandidates.sort(Comparator.comparing(stageEntryTimes::get, Comparator.nullsLast(Comparator.reverseOrder()))));
        List<CandidatePipelineStageRes> stageRes = rounds.stream().map(round -> CandidatePipelineStageRes.from(round, candidatesByRecruitmentPipelineStage.get(round.getId()))).toList();
        return CandidatePipelineRes.from(job.getPublicId(), job.getTitle(), candidates.size(), candidates.size() - closedApplicationCount,
                stageRes, rejected, offerCancelled, notJoined, evaluationList);
    }

    @Transactional
    public void move(String jobId, String candidateId, MoveCandidateReq request) {
        JobPosition job = positions.findForUpdate(jobId, AuthService.getLoggedInTenantId())
                .orElseThrow(() -> new InternalServerException("Job position not found"));
        access.assertReadAccess(AuthService.getLoggedInUser(), job);
        List<JobRecruitmentPipelineRound> rounds = stages.findByJobPositionIdOrderByOrderAsc(job.getId());
        JobApplication application = applications.findByPublicIdAndJobPositionId(candidateId, job.getId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        if (application.isClosed()) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        for (int i = 0; i + 1 < rounds.size(); i++) {
            JobRecruitmentPipelineRound from = rounds.get(i);
            JobRecruitmentPipelineRound to = rounds.get(i + 1);
            if (from.getPublicId().equals(request.fromStageId()) && to.getPublicId().equals(request.toStageId())
                    && from.getId().equals(application.getRecruitmentPipelineStage())) {
                if (from.getRoundType() == RecruitmentPipelineRoundType.EVALUATING) {
                    if (application.getEvaluationDecision() != CandidateEvaluationDecision.HIRE)
                        throw new CustomException(CustomExceptionType.JOB_EVALUATION_PASS_REQUIRED);
                    requireCompletedDecision(application, CustomExceptionType.JOB_EVALUATION_PASS_REQUIRED);
                }
                if (to.getRoundType() == RecruitmentPipelineRoundType.EVALUATING) {
                    if (application.getEvaluationPlanVersion() == null) {
                        throw new InternalServerException("Application has no evaluation plan version");
                    }
                    evaluations.initializeLocked(application, evaluationPlans.findByJobPositionIdAndPlanVersionOrderByOrderAsc(
                            job.getId(), application.getEvaluationPlanVersion()));
                }
                application.setRecruitmentPipelineStage(to.getId());
                application.setStageEnteredAt(LocalDateTime.now());
                if (to.getRoundType() == RecruitmentPipelineRoundType.ONBOARDED) {
                    application.setOnBoardedDateTime(LocalDateTime.now());
                }
                applications.save(application);
                return;
            }
        }
        throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
    }

    @Transactional
    public void reject(String jobId, String candidateId, RejectCandidateReq request) {
        close(jobId, candidateId, request, JobApplicationCloseType.REJECTED);
    }

    @Transactional
    public void cancelOffer(String jobId, String candidateId, RejectCandidateReq request) {
        close(jobId, candidateId, request, JobApplicationCloseType.OFFER_CANCELLED);
    }

    @Transactional
    public void notJoining(String jobId, String candidateId, RejectCandidateReq request) {
        close(jobId, candidateId, request, JobApplicationCloseType.NOT_JOINED);
    }

    private void close(String jobId, String candidateId, RejectCandidateReq request, JobApplicationCloseType closeType) {
        JobPosition job = positions.findForUpdate(jobId, AuthService.getLoggedInTenantId())
                .orElseThrow(() -> new InternalServerException("Job position not found"));
        access.assertReadAccess(AuthService.getLoggedInUser(), job);
        JobApplication application = applications.findByPublicIdAndJobPositionId(candidateId, job.getId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        if (application.isClosed()) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        List<JobRecruitmentPipelineRound> rounds = stages.findByJobPositionIdOrderByOrderAsc(job.getId());
        JobRecruitmentPipelineRound stage = rounds.stream()
                .filter(round -> round.getPublicId().equals(request.stageId())
                        && round.getId().equals(application.getRecruitmentPipelineStage()))
                .findFirst().orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        if (closeType == JobApplicationCloseType.REJECTED && stage.getRoundType() == RecruitmentPipelineRoundType.EVALUATING) {
            requireCompletedDecision(application, CustomExceptionType.JOB_EVALUATION_DECISION_REQUIRED);
        }
        if (closeType != JobApplicationCloseType.REJECTED) {
            if (rounds.stream().anyMatch(round -> round.getOrder() == null))
                throw new InternalServerException("Pipeline stage is missing its order");
            RecruitmentPipelineRoundType lowerType = closeType == JobApplicationCloseType.OFFER_CANCELLED
                    ? RecruitmentPipelineRoundType.EVALUATING : RecruitmentPipelineRoundType.HIRED;
            RecruitmentPipelineRoundType upperType = closeType == JobApplicationCloseType.OFFER_CANCELLED
                    ? RecruitmentPipelineRoundType.HIRED : RecruitmentPipelineRoundType.ONBOARDED;
            int lower = rounds.stream().filter(round -> round.getRoundType() == lowerType)
                    .map(JobRecruitmentPipelineRound::getOrder).findFirst()
                    .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
            int upper = rounds.stream().filter(round -> round.getRoundType() == upperType)
                    .map(JobRecruitmentPipelineRound::getOrder).findFirst()
                    .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
            int order = stage.getOrder();
            if (order >= upper || (closeType == JobApplicationCloseType.OFFER_CANCELLED ? order <= lower : order < lower))
                throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
        String reason = request.reason() == null ? null : request.reason().trim();
        application.setClosed(true);
        application.setClosedByUserId(AuthService.getLoggedInUser().getUserId());
        application.setClosedByUserPublicId(AuthService.getLoggedInUser().getPublicId());
        application.setApplicationCloseType(closeType);
        application.setClosedReason(reason == null || reason.isEmpty() ? null : reason);
        application.setConsiderForOtherOpenings(request.considerForOtherOpenings());
        application.setClosedAt(LocalDateTime.now());
        application.setClosedAtStageName(stage.getName());
        application.setClosedAtStageType(stage.getRoundType().name());
        applications.save(application);
    }

    private void requireCompletedDecision(JobApplication application, CustomExceptionType failure) {
        if (!application.isEvaluationsInitialized() || application.getEvaluationDecision() == null
                || CandidateEvaluationWorkflow.currentRound(application,
                        evaluationRounds.findByJobApplicationIdOrderByOrderAsc(application.getId())) != null) {
            throw new CustomException(failure);
        }
    }
}
