package com.deepconnect.ats.tenant.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;

@Data
public class TenantDetailsRes {
    private String id;
    private String name;
    private String description;
    private String jobBoardPath;
    private boolean hasLogo;
    private boolean hasHeaderLogo;
    private boolean hasBanner;
    private String ownerId;
    private SubscriptionTier subscriptionTier;
    private boolean hasFavicon;
    private boolean hasMenubarLogo;
    private boolean customizeSidebar;
    private boolean hasLoginSidebar;
    private SmtpSettings smtpSettings;

    @Data
    public static class SmtpSettings {
        private String host;
        private Integer port;
        private String username;
        private String security;
        private boolean hasPassword;
    }

    public static TenantDetailsRes fromWithSmtp(Tenant entity) {
        TenantDetailsRes res = from(entity);
        if (entity.getSmtpHost() != null) {
            SmtpSettings smtp = new SmtpSettings();
            smtp.setHost(entity.getSmtpHost());
            smtp.setPort(entity.getSmtpPort());
            smtp.setUsername(entity.getSmtpUsername());
            smtp.setSecurity(entity.getSmtpSecurity());
            smtp.setHasPassword(entity.getSmtpPasswordEncrypted() != null);
            res.setSmtpSettings(smtp);
        }
        return res;
    }
    
    public static TenantDetailsRes from(Tenant entity) {
        TenantDetailsRes res = new TenantDetailsRes();
        res.setId(entity.getPublicId());
        res.setName(entity.getName());
        res.setDescription(entity.getDescription());
        res.setJobBoardPath(entity.getJobBoardPath());
        res.setHasLogo(entity.getJobPostingLogoPath() != null);
        res.setHasHeaderLogo(entity.getHeaderLogoPath() != null);
        res.setHasBanner(entity.getBannerPath() != null);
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
