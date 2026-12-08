package com.deepconnect.ats.candidatepipeline.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.candidate.dto.CandidateEvaluationDto;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationLocationType;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationFeedback;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationFeedbackRepository;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.evaluationplan.enums.EvaluationPlanRoundType;
import com.deepconnect.ats.job.model.JobEvaluationPlanRound;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.service.JobPositionAccessService;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.user.model.User;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CandidateEvaluationService {
    private final JobPositionRepository positions;
    private final JobRecruitmentPipelineRoundRepository stages;
    private final JobApplicationRepository applications;
    private final CandidateEvaluationRoundRepository rounds;
    private final JobPositionAccessService access;
    private final UserRepository users;
    private final CandidateEvaluationFeedbackRepository feedbacks;

    @Transactional
    public CandidateEvaluationDto.Response get(String candidateId) {
        LoggedInUserDetails user = AuthService.getLoggedInUser();
        LockedCandidate candidate = lockCandidate(candidateId, true);
        JobPosition job = candidate.job();
        JobApplication application = candidate.application();
        List<CandidateEvaluationRound> candidateRounds = rounds.findByJobApplicationIdOrderByOrderAsc(application.getId());
        boolean active = !application.isClosed() && application.isEvaluationsInitialized() && isEvaluating(job, application);
        boolean assignmentOnly = CandidateInterviewAccess.assignmentOnly(user, job, access);
        boolean canManage = active && !assignmentOnly;
        if (active) advanceScheduledRound(application, candidateRounds);
        Set<String> candidateInterviewers = candidateRounds.stream()
                .filter(round -> round.getInterviewers() != null)
                .flatMap(round -> round.getInterviewers().stream()).collect(Collectors.toSet());
        List<UserSummaryRes> interviewers = users.findByTenantIdAndDeactivatedFalseAndLockedFalse(job.getTenantId())
                .stream().filter(interviewer -> !assignmentOnly || candidateInterviewers.contains(interviewer.getPublicId()))
                .map(UserSummaryRes::from).toList();
        CandidateEvaluationRound current = active && application.getEvaluationDecision() == null
                ? candidateRounds.stream().filter(round -> !round.getStatus().isTerminal())
                        .min(Comparator.comparing(CandidateEvaluationRound::getOrder)).orElse(null)
                : null;
        boolean canEnterFeedback = current != null && canGiveFeedback(current, user.getPublicId());
        List<Long> roundIds = candidateRounds.stream().map(CandidateEvaluationRound::getId).filter(Objects::nonNull).toList();
        Map<Long, List<CandidateEvaluationDto.SubmittedFeedback>> submitted = roundIds.isEmpty() ? Map.of()
                : feedbacks.findByCandidateEvaluationRoundIdInAndSubmittedTrue(roundIds).stream()
                    .collect(Collectors.groupingBy(CandidateEvaluationFeedback::getCandidateEvaluationRoundId,
                            Collectors.mapping(CandidateEvaluationDto.SubmittedFeedback::from, Collectors.toList())));
        return new CandidateEvaluationDto.Response(application.isEvaluationsInitialized(), application.getEvaluationDecision(),
                canManage, !assignmentOnly && canDecide(user, job), !assignmentOnly && canResolveConflict(user, job), candidateRounds.stream()
                        .map(round -> CandidateEvaluationDto.Round.from(round, canEnterFeedback && round == current,
                                round.getId() == null ? List.of() : submitted.getOrDefault(round.getId(), List.of()))).toList(),
                interviewers, user.getPublicId(),
                List.of(EvaluationResult.STRONG_HIRE, EvaluationResult.HIRE,
                        EvaluationResult.NO_HIRE, EvaluationResult.STRONG_NO_HIRE).stream()
                        .map(result -> new CandidateEvaluationDto.ResultOption(result, result.name())).toList());
    }

    private boolean canGiveFeedback(CandidateEvaluationRound round, String userPublicId) {
        return userPublicId != null && CandidateEvaluationWorkflow.isFeedbackStatus(round.getStatus())
                && round.getInterviewers() != null && round.getInterviewers().contains(userPublicId)
                && feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(round.getId(), userPublicId)
                        .map(feedback -> !feedback.isSubmitted()).orElse(true);
    }

    @Transactional
    public CandidateEvaluationDto.FeedbackResponse getFeedback(String candidateId, String roundId) {
        Context context = lockContext(candidateId, true);
        advanceScheduledRound(context.application(), context.rounds());
        CandidateEvaluationRound round = CandidateEvaluationWorkflow.requireFeedbackRound(context.application(),
                context.rounds(), roundId, AuthService.getLoggedInUser().getPublicId());
        String interviewerId = AuthService.getLoggedInUser().getPublicId();
        return CandidateEvaluationDto.FeedbackResponse.from(feedbacks
                .findByCandidateEvaluationRoundIdAndInterviewerId(round.getId(), interviewerId).orElse(null));
    }

    @Transactional
    public CandidateEvaluationDto.FeedbackResponse getSubmittedFeedback(String candidateId,
            String roundId, String interviewerId) {
        LockedCandidate candidate = lockCandidate(candidateId, true);
        JobPosition job = candidate.job();
        JobApplication application = candidate.application();
        if (!application.isClosed() && application.isEvaluationsInitialized() && isEvaluating(job, application)) {
            advanceScheduledRound(application, rounds.findByJobApplicationIdOrderByOrderAsc(application.getId()));
        }
        CandidateEvaluationRound round = rounds.findByPublicIdAndJobApplicationId(roundId, application.getId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        if (round.getInterviewers() == null || !round.getInterviewers().contains(interviewerId)) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
        CandidateEvaluationFeedback feedback = feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(round.getId(), interviewerId)
                .filter(CandidateEvaluationFeedback::isSubmitted)
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        return CandidateEvaluationDto.FeedbackResponse.from(feedback);
    }

    @Transactional
    public void saveFeedback(String candidateId, String roundId,
            CandidateEvaluationDto.FeedbackRequest request, boolean submit) {
        Context context = lockContext(candidateId, true);
        advanceScheduledRound(context.application(), context.rounds());
        String interviewerId = AuthService.getLoggedInUser().getPublicId();
        CandidateEvaluationRound round = CandidateEvaluationWorkflow.requireFeedbackRound(context.application(),
                context.rounds(), roundId, interviewerId);
        if (submit && request.result() == null) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
        CandidateEvaluationFeedback feedback = feedbacks
                .findByCandidateEvaluationRoundIdAndInterviewerId(round.getId(), interviewerId)
                .orElseGet(() -> {
                    CandidateEvaluationFeedback created = new CandidateEvaluationFeedback();
                    created.setCandidateEvaluationRoundId(round.getId());
                    created.setInterviewerId(interviewerId);
                    return created;
                });
        if (feedback.isSubmitted()) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        feedback.setResult(request.result());
        feedback.setOverallFeedback(blankToNull(request.overallFeedback()));
        feedback.setStrengths(blankToNull(request.strengths()));
        feedback.setAreasForImprovement(blankToNull(request.areasForImprovement()));
        if (submit) {
            feedback.setSubmitted(true);
            feedback.setSubmittedAt(Instant.now());
        }
        feedbacks.save(feedback);
        if (submit && CandidateEvaluationWorkflow.completeIfAllSubmitted(round,
                feedbacks.findByCandidateEvaluationRoundId(round.getId()))) {
            rounds.save(round);
            updateEvaluationCompletion(context);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void advanceScheduledRound(JobApplication application, List<CandidateEvaluationRound> candidateRounds) {
        CandidateEvaluationRound advanced = CandidateEvaluationWorkflow.advanceScheduledRound(application, candidateRounds, Instant.now());
        if (advanced != null) rounds.save(advanced);
    }

    /** Caller must check access and hold the job's write lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void initializeLocked(JobApplication application, List<JobEvaluationPlanRound> plan) {
        if (application.getId() == null) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        List<CandidateEvaluationRound> existing = rounds.findByJobApplicationIdOrderByOrderAsc(application.getId());
        List<CandidateEvaluationRound> snapshots = CandidateEvaluationWorkflow.initialize(application, plan, existing);
        rounds.saveAll(snapshots);
        applications.save(application);
    }

    @Transactional
    public void recordResult(String candidateId, String roundId, EvaluationResult result) {
        Context context = lockContext(candidateId);
        CandidateEvaluationRound current = CandidateEvaluationWorkflow.currentRound(context.application(), context.rounds());
        if (current != null && current.getStatus() == CandidateEvaluationStatus.CONFLICTING_FEEDBACK
                && !canResolveConflict(AuthService.getLoggedInUser(), context.job())) {
            throw new InternalServerException("Not sufficient access to resolve conflicting feedback");
        }
        rounds.save(CandidateEvaluationWorkflow.recordResult(context.application(), context.rounds(), roundId, result));
        updateEvaluationCompletion(context);
    }

    @Transactional
    public void changeStatus(String candidateId, String roundId, CandidateEvaluationStatus status) {
        Context context = lockContext(candidateId);
        rounds.save(CandidateEvaluationWorkflow.changeStatus(context.application(), context.rounds(), roundId, status));
    }

    @Transactional
    public void schedule(String candidateId, String roundId, Instant scheduledAt, Integer durationMinutes,
            EvaluationLocationType locationType, String location) {
        Context context = lockContext(candidateId);
        if (durationMinutes == null || durationMinutes <= 0 || locationType == null
                || location == null || location.isBlank() || location.length() > 1000) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        ensureNoSubmittedFeedback(context, roundId);
        CandidateEvaluationRound round = CandidateEvaluationWorkflow.schedule(context.application(), context.rounds(), roundId, scheduledAt);
        round.setDurationMinutes(durationMinutes);
        round.setLocationType(locationType);
        round.setLocation(location.trim());
        rounds.save(round);
    }

    @Transactional
    public void cancelRound(String candidateId, String roundId) {
        Context context = lockContext(candidateId);
        ensureNoSubmittedFeedback(context, roundId);
        rounds.save(CandidateEvaluationWorkflow.cancel(context.application(), context.rounds(), roundId));
        updateEvaluationCompletion(context);
        if (context.application().getEvaluationDecision() != null) applications.save(context.application());
    }

    private void updateEvaluationCompletion(Context context) {
        JobApplication application = context.application();
        if (application.getEvaluationDecision() != null || CandidateEvaluationWorkflow.currentRound(application, context.rounds()) != null
                || context.rounds().stream().noneMatch(round -> round.getStatus() == CandidateEvaluationStatus.COMPLETED)) return;
        JobPosition job = context.job();
        String managerId = job.getHiringManagers() == null || job.getHiringManagers().isEmpty()
                ? null : job.getHiringManagers().get(0);
        User assignee = (managerId == null ? java.util.Optional.<User>empty()
                : users.findByPublicIdAndDeactivatedFalseAndLockedFalse(managerId)
                        .filter(user -> Objects.equals(user.getTenantId(), job.getTenantId())))
                .orElseGet(() -> {
                    if (job.getOwnerId() == null) throw new InternalServerException("Job has no owner for the evaluation decision");
                    return users.findById(job.getOwnerId())
                        .filter(user -> Objects.equals(user.getTenantId(), job.getTenantId()))
                        .orElseThrow(() -> new InternalServerException("Cannot find the job owner for the evaluation decision"));
                });
        application.setEvaluationsCompleted(true);
        application.setEvaluationsCompletedAt(context.rounds().stream()
                .filter(round -> round.getStatus() == CandidateEvaluationStatus.COMPLETED)
                .map(CandidateEvaluationRound::getStatusChangedAt).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null));
        application.setEvaluationDecisionPending(true);
        application.setEvaluationDecisionPendingOnUserId(assignee.getId());
        application.setEvaluationDecisionPendingOnUserPublicId(assignee.getPublicId());
        application.setEvaluationDecisionPendingOnUserName(assignee.getName());
        applications.save(application);
    }

    private void ensureNoSubmittedFeedback(Context context, String roundId) {
        CandidateEvaluationRound current = CandidateEvaluationWorkflow.currentRound(context.application(), context.rounds());
        if (current != null && Objects.equals(roundId, current.getPublicId())
                && current.getInterviewers() != null && current.getInterviewers().size() > 1
                && feedbacks.findByCandidateEvaluationRoundId(current.getId()).stream()
                        .anyMatch(feedback -> feedback.isSubmitted()
                                && current.getInterviewers().contains(feedback.getInterviewerId()))) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
    }

    @Transactional
    public void addRound(String candidateId, String name, String description,
            EvaluationPlanRoundType type, List<String> interviewers, String addAfterRoundId) {
        Context context = lockContext(candidateId);
        validateInterviewers(interviewers, context.job().getTenantId());
        rounds.save(CandidateEvaluationWorkflow.addRound(context.application(), context.rounds(), name, description,
                type, interviewers, addAfterRoundId));
    }

    @Transactional
    public void changeInterviewers(String candidateId, String roundId, List<String> interviewers) {
        Context context = lockContext(candidateId);
        validateInterviewers(interviewers, context.job().getTenantId());
        rounds.save(CandidateEvaluationWorkflow.changeInterviewers(context.application(), context.rounds(), roundId, interviewers));
    }

    @Transactional
    public void decide(String candidateId, CandidateEvaluationDecision decision) {
        Context context = lockContext(candidateId);
        LoggedInUserDetails user = AuthService.getLoggedInUser();
        if (!canDecide(user, context.job())) {
            throw new InternalServerException("Not sufficient access to decide candidate evaluations");
        }
        CandidateEvaluationWorkflow.decide(context.application(), context.rounds(), decision);
        applications.save(context.application());
    }

    private boolean canDecide(LoggedInUserDetails user, JobPosition job) {
        return canResolveConflict(user, job) || user.hasPermission(PermissionType.JOB_POSITION_ADMIN);
    }

    private boolean canResolveConflict(LoggedInUserDetails user, JobPosition job) {
        return (user.getUserId() != null && Objects.equals(user.getUserId(), job.getOwnerId()))
                || (job.getHiringManagers() != null && job.getHiringManagers().contains(user.getPublicId()));
    }

    private LockedCandidate lockCandidate(String candidateId, boolean allowInterviewer) {
        LoggedInUserDetails user = AuthService.getLoggedInUser();
        String jobId = applications.findJobPublicIdForCandidate(candidateId, user.getTenantId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        JobPosition job = positions.findForUpdate(jobId, user.getTenantId())
                .orElseThrow(() -> new InternalServerException("Job position not found"));
        JobApplication application = applications.findByPublicIdAndJobPositionId(candidateId, job.getId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        if (allowInterviewer) CandidateInterviewAccess.assertRead(user, job, application.getId(), rounds, access);
        else {
            if (CandidateInterviewAccess.interviewerOnly(user))
                throw new InternalServerException("Not sufficient access to manage candidate evaluations");
            access.assertReadAccess(user, job);
        }
        return new LockedCandidate(job, application);
    }

    private Context lockContext(String candidateId) {
        return lockContext(candidateId, false);
    }

    private Context lockContext(String candidateId, boolean allowInterviewer) {
        LockedCandidate candidate = lockCandidate(candidateId, allowInterviewer);
        JobPosition job = candidate.job();
        JobApplication application = candidate.application();
        if (application.isClosed() || !isEvaluating(job, application) || !application.isEvaluationsInitialized()) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
        return new Context(job, application, rounds.findByJobApplicationIdOrderByOrderAsc(application.getId()));
    }

    private boolean isEvaluating(JobPosition job, JobApplication application) {
        return stages.findByJobPositionIdOrderByOrderAsc(job.getId()).stream()
                .anyMatch(stage -> Objects.equals(stage.getId(), application.getRecruitmentPipelineStage())
                        && stage.getRoundType() == RecruitmentPipelineRoundType.EVALUATING);
    }

    private void validateInterviewers(List<String> interviewers, Long tenantId) {
        if (interviewers == null || interviewers.stream().anyMatch(id -> id == null || id.isBlank())) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
        Set<String> ids = new HashSet<>(interviewers);
        if (ids.size() != interviewers.size()) throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        if (ids.isEmpty()) return;
        var matches = users.findByPublicIdInAndDeactivatedFalseAndLockedFalse(ids);
        if (matches.size() != ids.size() || matches.stream().anyMatch(user -> !Objects.equals(user.getTenantId(), tenantId))) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
    }

    private record LockedCandidate(JobPosition job, JobApplication application) {}
    private record Context(JobPosition job, JobApplication application, List<CandidateEvaluationRound> rounds) {}
}
