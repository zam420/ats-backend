package com.deepconnect.ats.candidate.dto;

import java.time.Instant;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record MyInterviewDto(String jobId, String jobTitle, String candidateId, String candidateName,
        String roundId, String roundName, Instant scheduledAt, Integer durationMinutes,
        CandidateEvaluationStatus status, String statusName, boolean feedbackSubmitted) {}
