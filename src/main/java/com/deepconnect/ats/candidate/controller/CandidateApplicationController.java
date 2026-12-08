package com.deepconnect.ats.candidate.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.deepconnect.ats.candidate.dto.CandidateApplicationRes;
import com.deepconnect.ats.candidate.dto.CandidateEvaluationDirectoryRes;
import com.deepconnect.ats.candidate.dto.CandidateJobDescriptionRes;
import com.deepconnect.ats.candidate.dto.CandidateResMin;
import com.deepconnect.ats.candidate.service.CandidateApplicationService;
import com.deepconnect.ats.candidatepipeline.dto.CandidateDirectoryRes;
import com.deepconnect.ats.candidatepipeline.service.CandidatePipelineService;
import com.deepconnect.ats.dto.ApiResult;

import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/candidate")
@RequiredArgsConstructor
@Validated
public class CandidateApplicationController {

    private final CandidateApplicationService candidateApplicationService;
    private final CandidatePipelineService candidatePipelineService;

    //only available to HRA and REC
    @PreAuthorize("hasAuthority('jpc')")
    @GetMapping("/all")
    public ApiResult<List<CandidateDirectoryRes>> candidates() {
        return ApiResult.success(candidatePipelineService.candidates());
    }

    @PreAuthorize("hasAuthority('jpc')")
    @GetMapping("/evaluations/all")
    public ApiResult<List<CandidateEvaluationDirectoryRes>> evaluations() {
        return ApiResult.success(candidatePipelineService.evaluationDirectory());
    }

    @PreAuthorize("hasAuthority('jps')")
    @GetMapping("/all/{jobId}")
    public ApiResult<List<CandidateResMin>> findAllAsList(@PathVariable String jobId) {
        return ApiResult.success(candidateApplicationService.findAllAsList(jobId));
    }

    @GetMapping("/{candidateId}")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<CandidateApplicationRes> get(@PathVariable @NotBlank String candidateId) {
        return ApiResult.success(candidateApplicationService.get(candidateId));
    }

    @GetMapping("/{candidateId}/job")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ApiResult<CandidateJobDescriptionRes> job(@PathVariable @NotBlank String candidateId) {
        return ApiResult.success(candidateApplicationService.jobDescription(candidateId));
    }

    @GetMapping("/{candidateId}/resume")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ResponseEntity<FileSystemResource> resume(@PathVariable @NotBlank String candidateId) {
        var resume = candidateApplicationService.resume(candidateId);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(resume.filename(), StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .body(new FileSystemResource(resume.path()));
    }

    @GetMapping("/{candidateId}/resume/doc-preview")
    @PreAuthorize("hasAnyAuthority('jps','itvs')")
    public ResponseEntity<ApiResult<String>> resumeDocPreview(@PathVariable @NotBlank String candidateId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(candidateApplicationService.resumeDocHtml(candidateId)));
    }
}
