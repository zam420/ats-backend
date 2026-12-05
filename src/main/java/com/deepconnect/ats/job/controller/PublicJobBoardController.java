package com.deepconnect.ats.job.controller;

import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.common.exception.ErrorRsp;
import com.deepconnect.ats.job.dto.JobFiltersResForCandidate;
import com.deepconnect.ats.job.dto.JobPositionCandidateRes;
import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.dto.JobPositionSummaryResForCandidate;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.service.JobPositionService;
import com.deepconnect.ats.jobapplication.dto.JobApplicationReq;
import com.deepconnect.ats.jobapplication.service.JobApplicationService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantLogoStorage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/public/job-boards/{path}")
@RequiredArgsConstructor
public class PublicJobBoardController {
    private final TenantRepository tenants;
    private final JobPositionRepository positions;
    private final JobPositionService jobs;
    private final JobApplicationService applications;

    @Value("${ats.logo.public-base-url:}")
    private String publicLogoBaseUrl;

    public record Board(String name, String headerLogoUrl, String bannerUrl, String faviconUrl,
            SubscriptionTier subscriptionTier, String menubarLogoUrl, String loginSidebarUrl) {}

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorRsp> status(ResponseStatusException exception) {
        int status = exception.getStatusCode().value();
        return ResponseEntity.status(status).body(ErrorRsp.of(HttpStatus.valueOf(status).getReasonPhrase(), status));
    }

    private Tenant tenant(String path) {
        return tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn(path, Set.of(TenantType.CLIENT, TenantType.OWNER))
                .filter(Tenant::isJobBoardEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResult<Board> board(@PathVariable String path) {
        Tenant tenant = tenant(path);
        boolean advancedBranding = tenant.getSubscriptionTier() != SubscriptionTier.CORE;
        return ApiResult.success(new Board(tenant.getName(),
                TenantLogoStorage.publicUrl(tenant.getHeaderLogoPath(), publicLogoBaseUrl),
                TenantLogoStorage.publicUrl(tenant.getBannerPath(), publicLogoBaseUrl),
                TenantLogoStorage.publicUrl(tenant.getFaviconPath(), publicLogoBaseUrl), tenant.getSubscriptionTier(),
                advancedBranding ? TenantLogoStorage.publicUrl(tenant.getMenubarLogoPath(), publicLogoBaseUrl) : null,
                advancedBranding ? TenantLogoStorage.publicUrl(tenant.getLoginSidebarPath(), publicLogoBaseUrl) : null));
    }

    @GetMapping("/filters")
    public ApiResult<JobFiltersResForCandidate> filters(@PathVariable String path) {
        tenant(path);
        return ApiResult.success(jobs.getFiltersForCandidates());
    }

    @GetMapping("/jobs")
    public ResponseEntity<ApiResult<AtsPageRsp<JobPositionSummaryResForCandidate>>> jobs(@PathVariable String path,
            @Valid JobPositionSearchQuery query) {
        Tenant tenant = tenant(path);
        if (query.getPageSize() == null || query.getPageSize() < 1 || query.getPageSize() > 100
                || query.getOrderBy() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        query.setCompanyId(tenant.getPublicId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(jobs.findAllForCandidate(query)));
    }

    @GetMapping("/jobs/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResult<JobPositionCandidateRes>> job(@PathVariable String path, @PathVariable String id) {
        Tenant tenant = tenant(path);
        positions.findByPublicIdAndStatusAndDeactivatedFalse(id, JobStatus.OPEN)
                .filter(job -> tenant.getId().equals(job.getTenantId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(jobs.findByPublicIdForCandidate(id)));
    }

    @PostMapping(value = "/jobs/{id}/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ApiResult<String> apply(@PathVariable String path, @PathVariable String id,
            @RequestPart("application") @Valid JobApplicationReq request,
            @RequestPart("resume") MultipartFile resume) {
        return ApiResult.success(applications.submitPublic(id, tenant(path).getId(), request, resume));
    }
}
