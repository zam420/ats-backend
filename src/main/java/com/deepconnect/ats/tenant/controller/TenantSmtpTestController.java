package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpTestReq;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class TenantSmtpTestController {
    private final TenantSmtpTestService service;

    @PreAuthorize("hasAuthority('clnc')")
    @PostMapping(value = "/api/tenant/smtp-test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResult<TenantSmtpTestService.TestResult> testNew(@RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForNewTenant(request));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping(value = "/api/tenant/{tenantId}/smtp-test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResult<TenantSmtpTestService.TestResult> testTenant(@PathVariable String tenantId, @RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForTenant(tenantId, request));
    }

    @PreAuthorize("hasAuthority('clncure')")
    @PostMapping(value = "/api/brand/smtp-test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResult<TenantSmtpTestService.TestResult> testBrand(@RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForCurrentBrand(request));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping(value = "/api/tenant/{tenantId}/smtp-test", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<TenantSmtpTestService.TestResult> testTenantWithBanners(@PathVariable String tenantId,
            @RequestPart("test") @Valid TenantSmtpTestReq request,
            @RequestPart(value = "emailHeaderBanner", required = false) MultipartFile header,
            @RequestPart(value = "emailFooterBanner", required = false) MultipartFile footer) {
        return ApiResult.success(service.testForTenant(tenantId, request, header, footer));
    }

    @PreAuthorize("hasAuthority('clncure')")
    @PostMapping(value = "/api/brand/smtp-test", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<TenantSmtpTestService.TestResult> testBrandWithBanners(
            @RequestPart("test") @Valid TenantSmtpTestReq request,
            @RequestPart(value = "emailHeaderBanner", required = false) MultipartFile header,
            @RequestPart(value = "emailFooterBanner", required = false) MultipartFile footer) {
        return ApiResult.success(service.testForCurrentBrand(request, header, footer));
    }
}
