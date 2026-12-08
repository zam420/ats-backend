package com.deepconnect.ats.candidate.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationLocationType;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.jobapplication.model.JobApplication;

import lombok.Getter;

@Getter
public class CandidatePipelineEvaluationRes extends CandidateResBase {
    private final String stageName;
    private final String stageType;
    private final String roundName;
    private final List<String> interviewers;
    private final CandidateEvaluationStatus status;
    private final String statusName;
    private final CandidateEvaluationDecision decision;
    private final boolean evaluationsCompleted;
    private final boolean evaluationDecisionPending;
    private final Instant scheduledAt;
    private final EvaluationLocationType locationType;
    private final Integer durationMinutes;
    private final String closedAtStageName;
    private final String closedAtStageType;
    private final String closedReason;
    private final Boolean considerForOtherOpenings;

    public CandidatePipelineEvaluationRes(JobApplication application, String stageName, String stageType,
            CandidateEvaluationRound round, Map<String, String> interviewerNames) {
        this(application, stageName, stageType, round, interviewerNames, round == null ? null : round.getStatus());
    }

    public CandidatePipelineEvaluationRes(JobApplication application, String stageName, String stageType,
            CandidateEvaluationRound round, Map<String, String> interviewerNames, CandidateEvaluationStatus status) {
        super(application);
        this.stageName = stageName;
        this.stageType = stageType;
        this.roundName = round == null ? null : round.getName();
        this.interviewers = round == null || round.getInterviewers() == null ? List.of()
                : round.getInterviewers().stream().map(id -> interviewerNames.getOrDefault(id, id)).toList();
        this.status = status;
        this.statusName = status == null ? null : status.name();
        this.decision = application.getEvaluationDecision();
        this.evaluationsCompleted = application.isEvaluationsCompleted();
        this.evaluationDecisionPending = application.isEvaluationDecisionPending();
        boolean showSchedule = round != null && status != null
                && status != CandidateEvaluationStatus.PENDING && status != CandidateEvaluationStatus.CANCELLED;
        this.scheduledAt = showSchedule ? round.getScheduledAt() : null;
        this.locationType = showSchedule ? round.getLocationType() : null;
        this.durationMinutes = showSchedule ? round.getDurationMinutes() : null;
        this.closedAtStageName = application.getClosedAtStageName();
        this.closedAtStageType = application.getClosedAtStageType();
        this.closedReason = application.getClosedReason();
        this.considerForOtherOpenings = application.getConsiderForOtherOpenings();
    }
}
