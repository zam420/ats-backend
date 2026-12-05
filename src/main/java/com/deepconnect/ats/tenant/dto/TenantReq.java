package com.deepconnect.ats.tenant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.util.List;
import org.hibernate.validator.constraints.Length;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;

@Data
public class TenantReq {

    private String id;

    private SubscriptionTier subscriptionTier;
    private Boolean customizeSidebar;
    private boolean removeFavicon;
    private boolean removeMenubarLogo;
    private boolean removeLoginSidebar;
    private Boolean emailHeaderBannerEnabled;
    private Boolean emailFooterBannerEnabled;
    private boolean removeEmailHeaderBanner;
    private boolean removeEmailFooterBanner;

    @Length(max = 100, message = "{field.common.name}{validation.lengthMax}")
    @NotBlank(message = "{field.common.name}{validation.notBlank}")
    private String name;

    @Length(max = 300, message = "{field.common.description}{validation.lengthMax}")
    private String description;

    @Length(min = 3, max = 50, message = "{field.tenant.jobBoardPath}{validation.length}")
    @Pattern(regexp = "[a-z0-9-]+", message = "{field.tenant.jobBoardPath}{validation.jobBoardPath}")
    @Pattern(regexp = "^(?!(?:account|activate|accept-invitation|api|applications|assets|cvmanagement|demo|demo1|demo2|forgot-password|interviews|job|jobs|layout|login|register|settings|talentpool|403|404|500)$).*$", message = "{field.tenant.jobBoardPath}{validation.reservedJobBoardPath}")
    private String jobBoardPath;
    private Boolean jobBoardEnabled;

    @Size(max = 5)
    private List<@Valid TenantSmtpReq> smtpAccounts;
}
