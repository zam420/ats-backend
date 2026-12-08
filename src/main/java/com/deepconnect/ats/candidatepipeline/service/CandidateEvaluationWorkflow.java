package com.deepconnect.ats.candidatepipeline.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationFeedback;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.evaluationplan.enums.EvaluationPlanRoundType;
import com.deepconnect.ats.job.model.JobEvaluationPlanRound;
import com.deepconnect.ats.jobapplication.model.JobApplication;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class CandidateEvaluationWorkflow {
    private CandidateEvaluationWorkflow() {}

    public static List<CandidateEvaluationRound> initialize(JobApplication application,
            List<JobEvaluationPlanRound> plan, List<CandidateEvaluationRound> existing) {
        if (application.getId() == null || application.getJobPositionId() == null || application.isClosed()
                || application.isEvaluationsInitialized() || existing == null || !existing.isEmpty()) {
            throw stale();
        }
        if (plan == null || plan.isEmpty()) {
            throw new InternalServerException("Cannot initialize evaluations without an evaluation plan");
        }
        List<JobEvaluationPlanRound> ordered = new ArrayList<>(plan);
        if (ordered.stream().anyMatch(round -> round == null || round.getOrder() == null || round.getOrder() < 0
                || round.getId() == null || !Objects.equals(round.getJobPositionId(), application.getJobPositionId())
                || round.getRoundType() == null || round.getName() == null || round.getName().isBlank())) {
            throw new InternalServerException("Invalid evaluation plan round");
        }
        ordered.sort(Comparator.comparing(JobEvaluationPlanRound::getOrder));
        Set<Integer> orders = new HashSet<>();
        Set<Long> planRoundIds = new HashSet<>();
        List<CandidateEvaluationRound> result = new ArrayList<>();
        for (JobEvaluationPlanRound template : ordered) {
            if (!orders.add(template.getOrder()) || !planRoundIds.add(template.getId())) {
                throw new InternalServerException("Duplicate evaluation plan round");
            }
            CandidateEvaluationRound round = new CandidateEvaluationRound();
            round.setJobApplicationId(application.getId());
            round.setPlanRoundId(template.getId());
            round.setOrder(result.size());
            round.setName(template.getName());
            round.setDescription(template.getDescription());
            round.setRoundType(template.getRoundType());
            round.setInterviewers(template.getInterviewers() == null ? null : new ArrayList<>(template.getInterviewers()));
            round.setStatusChangedAt(Instant.now());
            result.add(round);
        }
        application.setEvaluationsInitialized(true);
        application.setEvaluationDecision(null);
        return result;
    }

    public static CandidateEvaluationRound currentRound(JobApplication application, List<CandidateEvaluationRound> rounds) {
        validateRounds(application, rounds);
        return findCurrentRound(rounds);
    }

    public static CandidateEvaluationRound displayedRound(JobApplication application, List<CandidateEvaluationRound> rounds) {
        validateRounds(application, rounds, true);
        CandidateEvaluationRound current = findCurrentRound(rounds);
        return current != null ? current : rounds.stream()
                .max(Comparator.comparing(CandidateEvaluationRound::getOrder)).orElse(null);
    }

    private static CandidateEvaluationRound findCurrentRound(List<CandidateEvaluationRound> rounds) {
        return rounds.stream()
                .filter(round -> !round.getStatus().isTerminal())
                .min(Comparator.comparing(CandidateEvaluationRound::getOrder))
                .orElse(null);
    }

    public static CandidateEvaluationRound advanceScheduledRound(JobApplication application,
            List<CandidateEvaluationRound> rounds, Instant now) {
        if (application.getEvaluationDecision() != null) return null;
        CandidateEvaluationRound current = currentRound(application, rounds);
        if (!shouldAdvanceScheduledRound(application, current, now)) return null;
        current.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        current.setStatusChangedAt(now);
        return current;
    }

    public static boolean shouldAdvanceScheduledRound(JobApplication application, CandidateEvaluationRound current, Instant now) {
        if (application.getEvaluationDecision() != null || current == null
                || current.getStatus() != CandidateEvaluationStatus.SCHEDULED) return false;
        Integer duration = current.getDurationMinutes();
        if (current.getScheduledAt() == null || duration == null || duration <= 0) {
            log.warn("Cannot automatically advance scheduled evaluation round {}: missing or invalid schedule or duration",
                    current.getPublicId());
            return false;
        }
        Instant threshold = current.getScheduledAt().plusSeconds(Math.min(duration, 30) * 60L);
        return now.isAfter(threshold);
    }

    public static CandidateEvaluationRound recordResult(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId, EvaluationResult result) {
        if (result == null || application.getEvaluationDecision() != null) throw stale();
        CandidateEvaluationRound current = requireCurrent(application, rounds, roundId);
        current.setStatusChangedAt(Instant.now());
        current.setStatus(CandidateEvaluationStatus.COMPLETED);
        current.setResult(result);
        return current;
    }

    public static CandidateEvaluationRound changeStatus(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId, CandidateEvaluationStatus status) {
        if ((status != CandidateEvaluationStatus.PENDING && status != CandidateEvaluationStatus.AWAITING_FEEDBACK)
                || application.getEvaluationDecision() != null) {
            throw stale();
        }
        CandidateEvaluationRound current = requireCurrent(application, rounds, roundId);
        if (current.getStatus() == CandidateEvaluationStatus.CONFLICTING_FEEDBACK) throw stale();
        if (current.getStatus() != status) current.setStatusChangedAt(Instant.now());
        current.setStatus(status);
        return current;
    }

    public static CandidateEvaluationRound schedule(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId, Instant scheduledAt) {
        if (scheduledAt == null || application.getEvaluationDecision() != null) throw stale();
        CandidateEvaluationRound current = requireCurrent(application, rounds, roundId);
        if (current.getStatus() == CandidateEvaluationStatus.CONFLICTING_FEEDBACK) throw stale();
        current.setScheduledAt(scheduledAt);
        if (current.getStatus() != CandidateEvaluationStatus.SCHEDULED) current.setStatusChangedAt(Instant.now());
        current.setStatus(CandidateEvaluationStatus.SCHEDULED);
        return current;
    }

    public static CandidateEvaluationRound cancel(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId) {
        if (application.getEvaluationDecision() != null) throw stale();
        CandidateEvaluationRound current = requireCurrent(application, rounds, roundId);
        if (current.getStatus() == CandidateEvaluationStatus.CONFLICTING_FEEDBACK) throw stale();
        current.setStatus(CandidateEvaluationStatus.CANCELLED);
        current.setStatusChangedAt(Instant.now());
        if (rounds.stream().allMatch(round -> round.getStatus() == CandidateEvaluationStatus.CANCELLED)) {
            application.setEvaluationDecision(CandidateEvaluationDecision.NO_HIRE);
        }
        return current;
    }

    public static CandidateEvaluationRound requireFeedbackRound(JobApplication application,
            List<CandidateEvaluationRound> rounds, String roundId, String interviewerId) {
        if (application.getEvaluationDecision() != null || interviewerId == null) throw stale();
        CandidateEvaluationRound current = requireCurrent(application, rounds, roundId);
        if (!isFeedbackStatus(current.getStatus()) || current.getInterviewers() == null
                || !current.getInterviewers().contains(interviewerId)) {
            throw stale();
        }
        return current;
    }

    public static boolean isFeedbackStatus(CandidateEvaluationStatus status) {
        return status == CandidateEvaluationStatus.AWAITING_FEEDBACK;
    }

    public static boolean completeIfAllSubmitted(CandidateEvaluationRound round, List<CandidateEvaluationFeedback> feedbacks) {
        List<String> interviewers = round.getInterviewers();
        if (interviewers == null || interviewers.isEmpty()) return false;
        List<CandidateEvaluationFeedback> submitted = new ArrayList<>();
        for (String interviewer : interviewers) {
            CandidateEvaluationFeedback feedback = feedbacks.stream()
                    .filter(item -> item.isSubmitted() && interviewer.equals(item.getInterviewerId())
                            && item.getResult() != null)
                    .findFirst().orElse(null);
            if (feedback == null) return false;
            submitted.add(feedback);
        }
        long strongYes = count(submitted, EvaluationResult.STRONG_HIRE);
        long yes = count(submitted, EvaluationResult.HIRE);
        long strongNo = count(submitted, EvaluationResult.STRONG_NO_HIRE);
        long no = count(submitted, EvaluationResult.NO_HIRE);
        if (strongYes + yes > 0 && strongNo + no > 0) {
            round.setStatus(CandidateEvaluationStatus.CONFLICTING_FEEDBACK);
        } else {
            round.setResult(strongYes + yes > 0
                    ? (strongYes > yes ? EvaluationResult.STRONG_HIRE : EvaluationResult.HIRE)
                    : (strongNo > no ? EvaluationResult.STRONG_NO_HIRE : EvaluationResult.NO_HIRE));
            round.setStatus(CandidateEvaluationStatus.COMPLETED);
        }
        round.setStatusChangedAt(Instant.now());
        return true;
    }

    private static long count(List<CandidateEvaluationFeedback> feedbacks, EvaluationResult result) {
        return feedbacks.stream().filter(feedback -> feedback.getResult() == result).count();
    }

    public static void decide(JobApplication application, List<CandidateEvaluationRound> rounds,
            CandidateEvaluationDecision decision) {
        if (decision == null || application.getEvaluationDecision() != null || currentRound(application, rounds) != null) {
            throw stale();
        }
        application.setEvaluationDecision(decision);
    }

    public static CandidateEvaluationRound addRound(JobApplication application, List<CandidateEvaluationRound> rounds,
            String name, String description, EvaluationPlanRoundType type, List<String> interviewers, String addAfterRoundId) {
        CandidateEvaluationRound current = currentRound(application, rounds);
        if (application.getEvaluationDecision() != null || name == null || name.isBlank()
                || name.length() > 30 || (description != null && description.length() > 100) || type == null
                || current == null || addAfterRoundId == null || addAfterRoundId.isBlank()) {
            throw stale();
        }
        CandidateEvaluationRound selected = rounds.stream()
                .filter(item -> addAfterRoundId.equals(item.getPublicId()))
                .findFirst().orElseThrow(CandidateEvaluationWorkflow::stale);
        if (selected.getOrder() < current.getOrder()) throw stale();
        List<String> checkedInterviewers = copyInterviewers(interviewers);
        int maxOrder = rounds.stream().mapToInt(CandidateEvaluationRound::getOrder).max().orElseThrow();
        if (maxOrder == Integer.MAX_VALUE) throw new InternalServerException("Too many candidate evaluation rounds");
        CandidateEvaluationRound round = new CandidateEvaluationRound();
        round.setJobApplicationId(application.getId());
        round.setOrder(selected.getOrder() + 1);
        round.setName(name.trim());
        round.setDescription(description);
        round.setRoundType(type);
        round.setInterviewers(checkedInterviewers);
        round.setStatusChangedAt(Instant.now());
        rounds.stream().filter(item -> item.getOrder() > selected.getOrder())
                .forEach(item -> item.setOrder(item.getOrder() + 1));
        return round;
    }

    public static CandidateEvaluationRound changeInterviewers(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId, List<String> interviewers) {
        validateRounds(application, rounds);
        if (application.getEvaluationDecision() != null || roundId == null) throw stale();
        CandidateEvaluationRound round = requireCurrent(application, rounds, roundId);
        if (round.getStatus() != CandidateEvaluationStatus.PENDING
                && round.getStatus() != CandidateEvaluationStatus.SCHEDULED) throw stale();
        round.setInterviewers(copyInterviewers(interviewers));
        return round;
    }

    private static List<String> copyInterviewers(List<String> interviewers) {
        if (interviewers == null || interviewers.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(interviewers).size() != interviewers.size()) {
            throw stale();
        }
        return new ArrayList<>(interviewers);
    }

    private static CandidateEvaluationRound requireCurrent(JobApplication application, List<CandidateEvaluationRound> rounds,
            String roundId) {
        CandidateEvaluationRound current = currentRound(application, rounds);
        if (current == null || roundId == null || !roundId.equals(current.getPublicId())) throw stale();
        return current;
    }

    private static void validateRounds(JobApplication application, List<CandidateEvaluationRound> rounds) {
        validateRounds(application, rounds, false);
    }

    private static void validateRounds(JobApplication application, List<CandidateEvaluationRound> rounds, boolean allowClosed) {
        if (application.getId() == null || (!allowClosed && application.isClosed()) || !application.isEvaluationsInitialized() || rounds == null) {
            throw stale();
        }
        Set<Integer> orders = new HashSet<>();
        for (CandidateEvaluationRound round : rounds) {
            if (round == null || !Objects.equals(round.getJobApplicationId(), application.getId())
                    || round.getOrder() == null || round.getOrder() < 0 || !orders.add(round.getOrder())
                    || round.getStatus() == null || !round.isResultConsistent()) {
                throw new InternalServerException("Invalid candidate evaluation rounds");
            }
        }
    }

    private static CustomException stale() {
        return new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
    }
}
