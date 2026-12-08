package com.deepconnect.ats.candidate.dto;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationWorkflow;
import com.deepconnect.ats.jobapplication.model.JobApplication;

public record CandidateEvaluationSummary(String currentRoundName, CandidateEvaluationStatus currentStatus, String currentStatusName,
        List<String> currentOwners, long completedRounds, int totalRounds,
        long strongYes, long yes, long no, long strongNo, long cancelled,
        List<RoundResult> roundResults, CandidateEvaluationDecision decision, boolean evaluationsCompleted,
        boolean evaluationDecisionPending, String evaluationDecisionPendingOnUserName) {
    public record RoundResult(String name, EvaluationResult result, String resultName, CandidateEvaluationStatus status) {}

    public static CandidateEvaluationSummary from(JobApplication application, List<CandidateEvaluationRound> rounds,
            String jobOwner, Map<String, String> interviewerNames, String decisionOwner) {
        CandidateEvaluationRound current = CandidateEvaluationWorkflow.currentRound(application, rounds);
        CandidateEvaluationRound displayed = current != null ? current : rounds.stream()
                .max(Comparator.comparing(CandidateEvaluationRound::getOrder)).orElse(null);
        CandidateEvaluationStatus status = displayed == null ? CandidateEvaluationStatus.COMPLETED : displayed.getStatus();
        List<String> owners = current == null ? List.of()
                : current.getStatus() == CandidateEvaluationStatus.PENDING
                    ? (jobOwner == null || jobOwner.isBlank() ? List.of() : List.of(jobOwner))
                    : current.getInterviewers() == null ? List.of()
                    : current.getInterviewers().stream().map(id -> interviewerNames.getOrDefault(id, id)).toList();
        return new CandidateEvaluationSummary(displayed == null ? null : displayed.getName(),
                status, status.name(),
                owners,
                rounds.stream().filter(round -> round.getStatus().isTerminal()).count(),
                rounds.size(), count(rounds, EvaluationResult.STRONG_HIRE),
                count(rounds, EvaluationResult.HIRE), count(rounds, EvaluationResult.NO_HIRE),
                count(rounds, EvaluationResult.STRONG_NO_HIRE),
                rounds.stream().filter(round -> round.getStatus() == CandidateEvaluationStatus.CANCELLED).count(),
                rounds.stream().sorted(Comparator.comparing(CandidateEvaluationRound::getOrder))
                        .map(round -> new RoundResult(round.getName(), round.getResult(),
                                round.getResult() == null ? null : round.getResult().name(), round.getStatus())).toList(),
                application.getEvaluationDecision(), application.isEvaluationsCompleted(),
                application.isEvaluationDecisionPending(), decisionOwner);
    }

    private static long count(List<CandidateEvaluationRound> rounds, EvaluationResult result) {
        return rounds.stream().filter(round -> round.getResult() == result).count();
    }
}
