package com.deepconnect.ats.tenant.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;

@Data
public class TenantDetailsRes {
    private String id;
    private String name;
    private String description;
    private String jobBoardPath;
    private boolean jobBoardEnabled;
    private boolean hasLogo;
    private boolean hasHeaderLogo;
    private boolean hasBanner;
    private boolean hasEmailHeaderBanner;
    private boolean emailHeaderBannerEnabled;
    private boolean hasEmailFooterBanner;
    private boolean emailFooterBannerEnabled;
    private String ownerId;
    private SubscriptionTier subscriptionTier;
    private boolean hasFavicon;
    private boolean hasMenubarLogo;
    private boolean customizeSidebar;
    private boolean hasLoginSidebar;
    private List<SmtpSettings> smtpAccounts;

    @Data
    public static class SmtpSettings {
        private String id;
        private String host;
        private Integer port;
        private String username;
        private SmtpSecurityType security;
        private boolean hasPassword;
    }

    public static TenantDetailsRes fromWithSmtp(Tenant entity) {
        TenantDetailsRes res = from(entity);
        res.setSmtpAccounts(entity.getSmtpAccounts().stream().map(account -> {
            SmtpSettings smtp = new SmtpSettings();
            smtp.setId(account.getId());
            smtp.setHost(account.getHost());
            smtp.setPort(account.getPort());
            smtp.setUsername(account.getUsername());
            smtp.setSecurity(account.getSecurity());
            smtp.setHasPassword(account.getPasswordEncrypted() != null);
            return smtp;
        }).toList());
        return res;
    }
    
    public static TenantDetailsRes from(Tenant entity) {
        TenantDetailsRes res = new TenantDetailsRes();
        res.setId(entity.getPublicId());
        res.setName(entity.getName());
        res.setDescription(entity.getDescription());
        res.setJobBoardPath(entity.getJobBoardPath());
        res.setJobBoardEnabled(entity.isJobBoardEnabled());
        res.setHasLogo(entity.getJobPostingLogoPath() != null);
        res.setHasHeaderLogo(entity.getHeaderLogoPath() != null);
        res.setHasBanner(entity.getBannerPath() != null);
        res.setHasEmailHeaderBanner(entity.getEmailHeaderBannerPath() != null);
        res.setEmailHeaderBannerEnabled(entity.isEmailHeaderBannerEnabled());
        res.setHasEmailFooterBanner(entity.getEmailFooterBannerPath() != null);
        res.setEmailFooterBannerEnabled(entity.isEmailFooterBannerEnabled());
        res.setOwnerId(entity.getOwnerPublicId());
        res.setSubscriptionTier(entity.getSubscriptionTier());
        res.setHasFavicon(entity.getFaviconPath() != null);
        res.setHasMenubarLogo(entity.getMenubarLogoPath() != null);
        res.setCustomizeSidebar(entity.isCustomizeSidebar());
        res.setHasLoginSidebar(entity.getLoginSidebarPath() != null);
        return res;
    }

    public static List<TenantDetailsRes> fromList(List<Tenant> entities) {
        return entities.stream().map(TenantDetailsRes::from).toList();
    }
}
