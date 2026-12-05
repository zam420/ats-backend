package com.deepconnect.ats.tenant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TenantSmtpTestReq {
    @Valid
    @NotNull
    private TenantSmtpReq account;
    private boolean emailHeaderBannerEnabled;
    private boolean emailFooterBannerEnabled;
    private boolean removeEmailHeaderBanner;
    private boolean removeEmailFooterBanner;
}
