package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class TenantSmtpTestController {
    private final TenantSmtpTestService service;

    @PreAuthorize("hasAuthority('clnc')")
    @PostMapping("/api/tenant/smtp-test")
    public ApiResult<TenantSmtpTestService.TestResult> testNew(@RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForNewTenant(request));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping("/api/tenant/{tenantId}/smtp-test")
    public ApiResult<TenantSmtpTestService.TestResult> testTenant(@PathVariable String tenantId, @RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForTenant(tenantId, request));
    }

    @PreAuthorize("hasAuthority('clncure')")
    @PostMapping("/api/brand/smtp-test")
    public ApiResult<TenantSmtpTestService.TestResult> testBrand(@RequestBody @Valid TenantSmtpReq request) {
        return ApiResult.success(service.testForCurrentBrand(request));
    }
}
