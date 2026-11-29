package com.deepconnect.ats.candidatepipeline.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.candidate.dto.MyInterviewDto;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationFeedbackRepository;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MyInterviewService {
    private final CandidateEvaluationRoundRepository rounds;
    private final CandidateEvaluationFeedbackRepository feedbacks;
    private final JobRecruitmentPipelineRoundRepository stages;

    @Transactional(readOnly = true)
    public List<MyInterviewDto> list() {
        var user = AuthService.getLoggedInUser();
        if (user.getTenantId() == null || user.getPublicId() == null) return List.of();
        List<Object[]> assigned = rounds.findScheduledForTenant(user.getTenantId()).stream()
                .filter(row -> {
                    var round = (CandidateEvaluationRound) row[0];
                    var application = (JobApplication) row[1];
                    return Objects.equals(user.getTenantId(), application.getJobPosition().getTenantId())
                            && round.getInterviewers() != null && round.getInterviewers().contains(user.getPublicId());
                }).toList();
        if (assigned.isEmpty()) return List.of();
        List<Long> ids = assigned.stream().map(row -> ((CandidateEvaluationRound) row[0]).getId()).toList();
        Set<Long> submitted = new HashSet<>();
        feedbacks.findByCandidateEvaluationRoundIdInAndSubmittedTrue(ids).stream()
                .filter(feedback -> user.getPublicId().equals(feedback.getInterviewerId()))
                .forEach(feedback -> submitted.add(feedback.getCandidateEvaluationRoundId()));
        Map<Long, CandidateEvaluationRound> currentByApplication = new HashMap<>();
        Set<Long> checkedApplications = new HashSet<>();
        Instant now = Instant.now();
        List<MyInterviewDto> result = new ArrayList<>();
        for (Object[] row : assigned) {
            var round = (CandidateEvaluationRound) row[0];
            var application = (JobApplication) row[1];
            var job = application.getJobPosition();
            if (checkedApplications.add(application.getId()) && !application.isClosed()
                    && application.isEvaluationsInitialized() && application.getEvaluationDecision() == null
                    && stages.findByJobPositionIdOrderByOrderAsc(job.getId()).stream()
                        .anyMatch(stage -> Objects.equals(stage.getId(), application.getRecruitmentPipelineStage())
                                && stage.getRoundType() == RecruitmentPipelineRoundType.EVALUATING)) {
                var current = CandidateEvaluationWorkflow.currentRound(application,
                        rounds.findByJobApplicationIdOrderByOrderAsc(application.getId()));
                if (current != null) currentByApplication.put(application.getId(), current);
            }
            CandidateEvaluationStatus status = round.getStatus();
            var current = currentByApplication.get(application.getId());
            if (current != null && Objects.equals(current.getId(), round.getId())
                    && CandidateEvaluationWorkflow.shouldAdvanceScheduledRound(application, current, now)) {
                status = CandidateEvaluationStatus.AWAITING_FEEDBACK;
            }
            result.add(new MyInterviewDto(job.getPublicId(), job.getTitle(), application.getPublicId(),
                    application.getName(), round.getPublicId(), round.getName(), round.getScheduledAt(),
                    round.getDurationMinutes(), status, status.name(), submitted.contains(round.getId())));
        }
        return result;
    }
}
