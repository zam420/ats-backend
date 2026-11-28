package com.deepconnect.ats.candidate.dto;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.RoundEvaluationResult;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationWorkflow;
import com.deepconnect.ats.jobapplication.model.JobApplication;

public record CandidateEvaluationSummary(String currentRoundName, CandidateEvaluationStatus currentStatus, String currentStatusName,
        List<String> currentOwners, long completedRounds, int totalRounds,
        long strongYes, long yes, long no, long strongNo, long cancelled,
        List<RoundResult> roundResults, CandidateEvaluationDecision decision) {
    public record RoundResult(String name, RoundEvaluationResult result, String resultName) {}

    public static CandidateEvaluationSummary from(JobApplication application, List<CandidateEvaluationRound> rounds,
            String jobOwner, Map<String, String> interviewerNames) {
        CandidateEvaluationRound current = CandidateEvaluationWorkflow.currentRound(application, rounds);
        CandidateEvaluationRound displayed = current != null ? current : rounds.stream()
                .max(Comparator.comparing(CandidateEvaluationRound::getOrder)).orElse(null);
        CandidateEvaluationStatus status = current == null ? CandidateEvaluationStatus.COMPLETED : current.getStatus();
        List<String> owners = current == null ? List.of()
                : current.getStatus() == CandidateEvaluationStatus.PENDING
                    ? (jobOwner == null || jobOwner.isBlank() ? List.of() : List.of(jobOwner))
                    : current.getInterviewers() == null ? List.of()
                    : current.getInterviewers().stream().map(id -> interviewerNames.getOrDefault(id, id)).toList();
        return new CandidateEvaluationSummary(displayed == null ? null : displayed.getName(),
                status, status.name(),
                owners,
                rounds.stream().filter(round -> round.getStatus() == CandidateEvaluationStatus.COMPLETED).count(),
                rounds.size(), count(rounds, RoundEvaluationResult.STRONG_HIRE),
                count(rounds, RoundEvaluationResult.HIRE), count(rounds, RoundEvaluationResult.NO_HIRE),
                count(rounds, RoundEvaluationResult.STRONG_NO_HIRE), count(rounds, RoundEvaluationResult.CANCELLED),
                rounds.stream().sorted(Comparator.comparing(CandidateEvaluationRound::getOrder))
                        .map(round -> new RoundResult(round.getName(), round.getResult(),
                                round.getResult() == null ? null : round.getResult().name())).toList(),
                application.getEvaluationDecision());
    }

    private static long count(List<CandidateEvaluationRound> rounds, RoundEvaluationResult result) {
        return rounds.stream().filter(round -> round.getResult() == result).count();
    }
}
