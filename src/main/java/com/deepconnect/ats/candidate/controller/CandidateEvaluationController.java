package com.deepconnect.ats.candidate.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.deepconnect.ats.candidate.dto.CandidateEvaluationDto;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationService;
import com.deepconnect.ats.dto.ApiResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/evaluation/{candidateId}")
@RequiredArgsConstructor
@Validated
public class CandidateEvaluationController {
    private final CandidateEvaluationService service;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<CandidateEvaluationDto.Response> get(@PathVariable @NotBlank String candidateId) {
        return ApiResult.success(service.get(candidateId));
    }

    @PostMapping("/rounds")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> addRound(@PathVariable @NotBlank String candidateId,
            @RequestBody @Valid CandidateEvaluationDto.AddRoundRequest request) {
        service.addRound(candidateId, request.name(), request.description(), request.roundType(), request.interviewers(),
                request.addAfterRoundId());
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/result")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> result(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.ResultRequest request) {
        service.recordResult(candidateId, roundId, request.result());
        return ApiResult.success(true);
    }

    @GetMapping("/rounds/{roundId}/feedback")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<CandidateEvaluationDto.FeedbackResponse> feedback(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId) {
        return ApiResult.success(service.getFeedback(candidateId, roundId));
    }

    @GetMapping("/rounds/{roundId}/feedback/{interviewerId}")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<CandidateEvaluationDto.FeedbackResponse> submittedFeedback(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId,
            @PathVariable @NotBlank String interviewerId) {
        return ApiResult.success(service.getSubmittedFeedback(candidateId, roundId, interviewerId));
    }

    @PostMapping("/rounds/{roundId}/feedback/draft")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<Boolean> saveFeedbackDraft(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.FeedbackRequest request) {
        service.saveFeedback(candidateId, roundId, request, false);
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/feedback/submit")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<Boolean> submitFeedback(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.FeedbackRequest request) {
        service.saveFeedback(candidateId, roundId, request, true);
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/status")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> status(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.StatusRequest request) {
        service.changeStatus(candidateId, roundId, request.status());
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/schedule")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> schedule(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.ScheduleRequest request) {
        service.schedule(candidateId, roundId, request.scheduledAt(), request.durationMinutes(), request.locationType(), request.location());
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/cancel")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> cancelRound(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId) {
        service.cancelRound(candidateId, roundId);
        return ApiResult.success(true);
    }

    @PostMapping("/rounds/{roundId}/interviewers")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> interviewers(@PathVariable @NotBlank String candidateId,
            @PathVariable @NotBlank String roundId, @RequestBody @Valid CandidateEvaluationDto.InterviewersRequest request) {
        service.changeInterviewers(candidateId, roundId, request.interviewers());
        return ApiResult.success(true);
    }

    @PostMapping("/decision")
    @PreAuthorize("hasAuthority('jps')")
    public ApiResult<Boolean> decision(@PathVariable @NotBlank String candidateId,
            @RequestBody @Valid CandidateEvaluationDto.DecisionRequest request) {
        service.decide(candidateId, request.decision());
        return ApiResult.success(true);
    }
}
