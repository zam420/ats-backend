package com.deepconnect.ats.candidate.dto;

import java.util.List;
import java.util.Map;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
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

    public CandidatePipelineEvaluationRes(JobApplication application, String stageName, String stageType,
            CandidateEvaluationRound round, Map<String, String> interviewerNames) {
        super(application);
        this.stageName = stageName;
        this.stageType = stageType;
        this.roundName = round == null ? null : round.getName();
        this.interviewers = round == null || round.getInterviewers() == null ? List.of()
                : round.getInterviewers().stream().map(id -> interviewerNames.getOrDefault(id, id)).toList();
        this.status = round == null ? null : round.getStatus();
        this.statusName = status == null ? null : status.name();
        this.decision = application.getEvaluationDecision();
    }
}
