package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.common.dto.EnumsExtendedRes;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tenant")
@RequiredArgsConstructor
public class TenantFiltersController {
    private final EnumsResService enums;

    public record Filters(List<EnumsExtendedRes> subscriptionTiers, List<EnumsExtendedRes> smtpSecurityTypes) {}

    @PreAuthorize("hasAnyAuthority('clnc', 'clne', 'clncure')")
    @GetMapping("/filters")
    public ApiResult<Filters> filters() {
        return ApiResult.success(new Filters(enums.from(SubscriptionTier.values()), enums.from(SmtpSecurityType.values())));
    }
}
