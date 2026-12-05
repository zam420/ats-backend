package com.deepconnect.ats.tenant.service;

import org.springframework.stereotype.Service;

import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.common.utils.Validation;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantRes;
import com.deepconnect.ats.tenant.dto.TenantResBase;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType;
import com.deepconnect.ats.tenant.dto.TenantDetailsRes;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.common.exception.CustomException;

import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;
import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenantRepository;
    private final TenantAccessService tenantAccessService;
    private final TenantLogoStorage logoStorage;
    private final TenantSmtpSecret smtpSecret;

    private String save(Tenant plan, TenantReq req) {
        String jobBoardPath = req.getJobBoardPath();
        if (jobBoardPath != null) Validation.validateLength(ValidationFieldType.JOB_BOARD_PATH, 3, 50, jobBoardPath.length());
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        plan.setModifiedByUserId(loggedInUser.getUserId());
        plan.setModifiedByUserPublicId(loggedInUser.getPublicId());
        plan.setName(req.getName().trim());
        plan.setDescription(req.getDescription());
        plan.setJobBoardPath(jobBoardPath);
        plan.setJobBoardEnabled(jobBoardEnabled(req));
        saveSmtpAccounts(req, plan);
        return tenantRepository.save(plan).getPublicId();
    }

    @Transactional
    public String create(TenantReq req) {
        return create(req, null, null, null);
    }

    @Transactional
    public String create(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner) {
        return create(req, logo, headerLogo, banner, null, null);
    }

    @Transactional
    public String create(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar) {
        return create(req, logo, headerLogo, banner, favicon, sidebar, null);
    }

    @Transactional
    public String create(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinAllForCreation(req.getName());
        if (req.getJobBoardPath() != null && tenantRepository.existsByJobBoardPath(req.getJobBoardPath())) {
            throw new CustomException(CustomExceptionType.DUPLICATE_JOB_BOARD_PATH);
        }
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        tenant.setSubscriptionTier(req.getSubscriptionTier() == null ? SubscriptionTier.CORE : req.getSubscriptionTier());
        tenant.setCustomizeSidebar(tenant.getSubscriptionTier() != SubscriptionTier.CORE && Boolean.TRUE.equals(req.getCustomizeSidebar()));
        tenant.setCreatedByUserId(loggedInUser.getUserId());
        tenant.setCreatedByUserPublicId(loggedInUser.getPublicId());
        tenant.setOwnerId(loggedInUser.getUserId());
        tenant.setOwnerPublicId(loggedInUser.getPublicId());
        validateBoardImages(req, tenant, headerLogo, banner);
        validateSmtp(req, tenant);
        validateSidebarImages(req, tenant, favicon, menubarLogo);
        storeImages(tenant, logo, headerLogo, banner);
        storeAdvancedImages(req, tenant, favicon, sidebar, menubarLogo);
        return this.save(tenant, req);
    }

    @Transactional
    public String update(TenantReq req) {        
        return update(req, null, null, null);
    }

    @Transactional
    public String update(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner) {
        return update(req, logo, headerLogo, banner, null, null);
    }

    @Transactional
    public String update(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar) {
        return update(req, logo, headerLogo, banner, favicon, sidebar, null);
    }

    @Transactional
    public String update(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo) {
        return update(req, logo, headerLogo, banner, favicon, sidebar, menubarLogo, null, null);
    }

    @Transactional
    public String update(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo,
            MultipartFile emailHeaderBanner, MultipartFile emailFooterBanner) {
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid Tenant Id: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        Tenant tenant = (req.getSmtpAccounts() == null
                ? tenantRepository.findByDeactivatedFalseAndPublicId(req.getId())
                : tenantRepository.findForSmtpUpdateByPublicId(req.getId()))
                .orElseThrow(() -> new InternalServerException(String.format("Tenant not found: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        tenantAccessService.assertWriteAccess(loggedInUser, tenant);
        if (req.getSubscriptionTier() != null) tenant.setSubscriptionTier(req.getSubscriptionTier());
        if (tenant.getSubscriptionTier() == SubscriptionTier.CORE) tenant.setCustomizeSidebar(false);
        else if (req.getCustomizeSidebar() != null) tenant.setCustomizeSidebar(req.getCustomizeSidebar());
        return updateTenant(req, tenant, logo, headerLogo, banner, favicon, sidebar, menubarLogo, emailHeaderBanner, emailFooterBanner);
    }

    @Transactional
    public String updateCurrentBrand(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar) {
        return updateCurrentBrand(req, logo, headerLogo, banner, favicon, sidebar, null);
    }

    @Transactional
    public String updateCurrentBrand(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo) {
        return updateCurrentBrand(req, logo, headerLogo, banner, favicon, sidebar, menubarLogo, null, null);
    }

    @Transactional
    public String updateCurrentBrand(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner,
            MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo,
            MultipartFile emailHeaderBanner, MultipartFile emailFooterBanner) {
        Tenant tenant = req.getSmtpAccounts() == null ? getCurrentTenant()
                : tenantRepository.findForSmtpUpdateById(AuthService.getLoggedInUser().getTenantId())
                    .orElseThrow(() -> new InternalServerException("Tenant not found: User:" + AuthService.getLoggedInUser().getPublicId()));
        if (req.getId() == null || !req.getId().equals(tenant.getPublicId()))
            throw new InternalServerException("Invalid tenant for current brand update");
        if (req.getSubscriptionTier() != null && req.getSubscriptionTier() != tenant.getSubscriptionTier())
            throw new IllegalArgumentException("Subscription tier cannot be changed through brand setup");
        if (tenant.getSubscriptionTier() != SubscriptionTier.CORE && req.getCustomizeSidebar() != null)
            tenant.setCustomizeSidebar(req.getCustomizeSidebar());
        return updateTenant(req, tenant, logo, headerLogo, banner, favicon, sidebar, menubarLogo, emailHeaderBanner, emailFooterBanner);
    }

    private String updateTenant(TenantReq req, Tenant tenant, MultipartFile logo, MultipartFile headerLogo,
            MultipartFile banner, MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo,
            MultipartFile emailHeaderBanner, MultipartFile emailFooterBanner) {
        this.assertUniqueWithinAllForUpdate(req.getName(), tenant.getId());
        if (req.getJobBoardPath() != null && tenantRepository.existsByJobBoardPathAndIdNot(req.getJobBoardPath(), tenant.getId())) {
            throw new CustomException(CustomExceptionType.DUPLICATE_JOB_BOARD_PATH);
        }
        validateBoardImages(req, tenant, headerLogo, banner);
        validateSmtp(req, tenant);
        validateSidebarImages(req, tenant, favicon, menubarLogo);
        if ((req.isRemoveEmailHeaderBanner() && emailHeaderBanner != null)
                || (req.isRemoveEmailFooterBanner() && emailFooterBanner != null))
            throw new IllegalArgumentException("Cannot upload and remove the same email banner");
        storeImages(tenant, logo, headerLogo, banner);
        storeAdvancedImages(req, tenant, favicon, sidebar, menubarLogo);
        if (req.getEmailHeaderBannerEnabled() != null) tenant.setEmailHeaderBannerEnabled(req.getEmailHeaderBannerEnabled());
        if (req.getEmailFooterBannerEnabled() != null) tenant.setEmailFooterBannerEnabled(req.getEmailFooterBannerEnabled());
        tenant.setEmailHeaderBannerPath(storeEmailBanner(tenant.getEmailHeaderBannerPath(),
                req.isRemoveEmailHeaderBanner(), emailHeaderBanner, ImageType.EMAIL_HEADER_BANNER));
        tenant.setEmailFooterBannerPath(storeEmailBanner(tenant.getEmailFooterBannerPath(),
                req.isRemoveEmailFooterBanner(), emailFooterBanner, ImageType.EMAIL_FOOTER_BANNER));
        return this.save(tenant, req);
    }

    private String storeEmailBanner(String oldPath, boolean remove, MultipartFile upload, ImageType type) {
        if (remove) {
            if (oldPath != null) logoStorage.deleteAfterCommit(oldPath);
            return null;
        }
        return upload != null ? logoStorage.store(upload, oldPath, type) : oldPath;
    }

    private void storeAdvancedImages(TenantReq req, Tenant tenant, MultipartFile favicon, MultipartFile sidebar, MultipartFile menubarLogo) {
        if ((req.isRemoveFavicon() && favicon != null) || (req.isRemoveMenubarLogo() && menubarLogo != null)
                || (req.isRemoveLoginSidebar() && sidebar != null))
            throw new IllegalArgumentException("Cannot upload and remove the same image");
        if (tenant.getSubscriptionTier() == SubscriptionTier.CORE) {
            if (favicon != null || sidebar != null || menubarLogo != null)
                throw new IllegalArgumentException("Advanced branding requires Plus or Pro");
            if (tenant.getFaviconPath() != null) logoStorage.deleteAfterCommit(tenant.getFaviconPath());
            if (tenant.getLoginSidebarPath() != null) logoStorage.deleteAfterCommit(tenant.getLoginSidebarPath());
            if (tenant.getMenubarLogoPath() != null) logoStorage.deleteAfterCommit(tenant.getMenubarLogoPath());
            tenant.setFaviconPath(null);
            tenant.setLoginSidebarPath(null);
            tenant.setMenubarLogoPath(null);
            return;
        }

        if (req.isRemoveFavicon() && tenant.getFaviconPath() != null) {
            logoStorage.deleteAfterCommit(tenant.getFaviconPath());
            tenant.setFaviconPath(null);
        }
        if (req.isRemoveLoginSidebar() && tenant.getLoginSidebarPath() != null) {
            logoStorage.deleteAfterCommit(tenant.getLoginSidebarPath());
            tenant.setLoginSidebarPath(null);
        }
        if (req.isRemoveMenubarLogo() && tenant.getMenubarLogoPath() != null) {
            logoStorage.deleteAfterCommit(tenant.getMenubarLogoPath());
            tenant.setMenubarLogoPath(null);
        }
        if (favicon != null) tenant.setFaviconPath(logoStorage.store(favicon, tenant.getFaviconPath(), ImageType.FAVICON));
        if (sidebar != null) tenant.setLoginSidebarPath(logoStorage.store(sidebar, tenant.getLoginSidebarPath(), ImageType.LOGIN_SIDEBAR));
        if (menubarLogo != null) tenant.setMenubarLogoPath(logoStorage.store(menubarLogo, tenant.getMenubarLogoPath(), ImageType.MENUBAR));
    }

    private void validateSidebarImages(TenantReq req, Tenant tenant, MultipartFile favicon, MultipartFile menubarLogo) {
        if ((req.isRemoveFavicon() && favicon != null) || (req.isRemoveMenubarLogo() && menubarLogo != null))
            throw new IllegalArgumentException("Cannot upload and remove the same image");
        if (tenant.getSubscriptionTier() == SubscriptionTier.CORE) return;
        if (!tenant.isCustomizeSidebar() && favicon == null && menubarLogo == null) return;
        if (favicon == null && (req.isRemoveFavicon() || tenant.getFaviconPath() == null))
            throw new CustomException(CustomExceptionType.FAVICON_REQUIRED);
        if (menubarLogo == null && (req.isRemoveMenubarLogo() || tenant.getMenubarLogoPath() == null))
            throw new CustomException(CustomExceptionType.MENUBAR_LOGO_REQUIRED);
    }

    private void validateBoardImages(TenantReq req, Tenant tenant, MultipartFile headerLogo, MultipartFile banner) {
        if (jobBoardEnabled(req)
                && (req.getJobBoardPath() == null || req.getJobBoardPath().isBlank()
                || (headerLogo == null && tenant.getHeaderLogoPath() == null)
                || (banner == null && tenant.getBannerPath() == null))) {
            throw new CustomException(CustomExceptionType.INVALID_JOB_BOARD_SETUP);
        }
    }

    private boolean jobBoardEnabled(TenantReq req) {
        return req.getJobBoardEnabled() != null ? req.getJobBoardEnabled() : req.getJobBoardPath() != null;
    }

    private void validateSmtp(TenantReq req, Tenant tenant) {
        if (req.getSmtpAccounts() == null) return;
        if (req.getSmtpAccounts().size() > 5) throw new IllegalArgumentException("At most five SMTP accounts are allowed");
        Set<String> ids = new HashSet<>();
        Set<String> usernames = new HashSet<>();
        for (TenantSmtpReq smtp : req.getSmtpAccounts()) {
            if (smtp == null || smtp.getUsername() == null || smtp.getUsername().isBlank()
                    || !usernames.add(smtp.getUsername().trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("SMTP usernames must be unique within the tenant");
            }
            TenantSmtpAccount existing = null;
            if (smtp.getId() != null) {
                if (!ids.add(smtp.getId())) throw new IllegalArgumentException("Duplicate SMTP account");
                existing = tenant.getSmtpAccounts().stream()
                        .filter(account -> Objects.equals(account.getId(), smtp.getId())).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("SMTP account does not belong to tenant"));
            }
            if ((smtp.getPassword() == null || smtp.getPassword().isEmpty())
                    && (existing == null || existing.getPasswordEncrypted() == null
                        || !Objects.equals(existing.getHost(), smtp.getHost() == null ? null : smtp.getHost().trim())
                        || !Objects.equals(existing.getPort(), smtp.getPort())
                        || !existing.getUsername().equalsIgnoreCase(smtp.getUsername().trim())
                        || existing.getSecurity() != smtp.getSecurity())) {
                throw new CustomException(CustomExceptionType.SMTP_PASSWORD_REQUIRED);
            }
        }
    }

    private void saveSmtpAccounts(TenantReq req, Tenant tenant) {
        if (req.getSmtpAccounts() == null) return;
        Set<String> retained = new HashSet<>();
        for (TenantSmtpReq smtp : req.getSmtpAccounts()) {
            if (smtp.getId() != null) retained.add(smtp.getId());
        }
        boolean needsFlush = tenant.getSmtpAccounts().removeIf(account -> account.getId() != null && !retained.contains(account.getId()));
        for (TenantSmtpAccount account : tenant.getSmtpAccounts()) {
            TenantSmtpReq requested = req.getSmtpAccounts().stream()
                    .filter(item -> Objects.equals(item.getId(), account.getId())).findFirst().orElse(null);
            if (account.getId() != null && requested != null && !account.getUsername().equals(requested.getUsername().trim())) {
                account.setUsername("~smtp-" + java.util.UUID.randomUUID());
                needsFlush = true;
            }
        }
        if (needsFlush) tenantRepository.flush();
        for (TenantSmtpReq smtp : req.getSmtpAccounts()) {
            TenantSmtpAccount account = smtp.getId() == null ? new TenantSmtpAccount() : tenant.getSmtpAccounts().stream()
                    .filter(item -> Objects.equals(item.getId(), smtp.getId())).findFirst().orElseThrow();
            if (smtp.getId() == null) {
                account.setTenant(tenant);
                tenant.getSmtpAccounts().add(account);
            }
            account.setHost(smtp.getHost().trim());
            account.setPort(smtp.getPort());
            account.setUsername(smtp.getUsername().trim());
            account.setSecurity(smtp.getSecurity());
            if (smtp.getPassword() != null && !smtp.getPassword().isEmpty()) {
                account.setPasswordEncrypted(smtpSecret.encrypt(smtp.getPassword()));
            }
        }
    }

    private void storeImages(Tenant tenant, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner) {
        if (logo != null) tenant.setJobPostingLogoPath(logoStorage.store(logo, tenant.getJobPostingLogoPath(), ImageType.JOB_POSTING));
        if (headerLogo != null) tenant.setHeaderLogoPath(logoStorage.store(headerLogo, tenant.getHeaderLogoPath(), ImageType.HEADER));
        if (banner != null) tenant.setBannerPath(logoStorage.store(banner, tenant.getBannerPath(), ImageType.BANNER));
    }

    @Transactional
    public void deactivate(String publicId) {
        Tenant tenant = tenantRepository.findByDeactivatedFalseAndPublicId(publicId).orElseThrow(() -> new InternalServerException(String.format("Tenant not found: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        tenantAccessService.assertWriteAccess(loggedInUser, tenant);
        tenant.setDeactivated(true);
        tenant.setModifiedByUserId(loggedInUser.getUserId());
        tenant.setModifiedByUserPublicId(loggedInUser.getPublicId());
        tenantRepository.save(tenant);
    }

    @Transactional(readOnly = true)
    public TenantDetailsRes findByDeactivatedFalseAndPublicId(String publicId) {
        Tenant tenant = tenantRepository.findByDeactivatedFalseAndPublicId(publicId).orElseThrow(() -> new InternalServerException("Tenant not found: " + publicId));
        tenantAccessService.assertReadAccess(AuthService.getLoggedInUser(), tenant);
        return TenantDetailsRes.fromWithSmtp(tenant);
    }

    @Transactional(readOnly = true)
    public TenantDetailsRes findCurrent() {
        return TenantDetailsRes.from(getCurrentTenant());
    }

    @Transactional(readOnly = true)
    public TenantDetailsRes findCurrentBrand() {
        return TenantDetailsRes.fromWithSmtp(getCurrentTenant());
    }

    @Transactional(readOnly = true)
    public String findCurrentJobBoardPath() {
        Tenant tenant = getCurrentTenant();
        return tenant.getType() == TenantType.CLIENT && tenant.isJobBoardEnabled() ? tenant.getJobBoardPath() : null;
    }

    public record SidebarBranding(SubscriptionTier subscriptionTier, String headerLogoUrl, String faviconUrl) {}

    public record UserBranding(String path, boolean jobBoardEnabled, SidebarBranding sidebarBranding) {}

    @Transactional(readOnly = true)
    public UserBranding findCurrentUserBranding(String publicBaseUrl) {
        Tenant tenant = getCurrentTenant();
        String path = (tenant.getType() == TenantType.CLIENT || tenant.getType() == TenantType.OWNER) && StringUtils.hasText(tenant.getJobBoardPath())
                ? tenant.getJobBoardPath() : "";
        return new UserBranding(path, tenant.getType() == TenantType.CLIENT && tenant.isJobBoardEnabled(),
                sidebarBranding(tenant, publicBaseUrl));
    }

    private SidebarBranding sidebarBranding(Tenant tenant, String publicBaseUrl) {
        if (tenant.getSubscriptionTier() == SubscriptionTier.CORE || !tenant.isCustomizeSidebar())
            return new SidebarBranding(tenant.getSubscriptionTier(), null, null);
        return new SidebarBranding(tenant.getSubscriptionTier(),
                TenantLogoStorage.publicUrl(tenant.getMenubarLogoPath(), publicBaseUrl),
                TenantLogoStorage.publicUrl(tenant.getFaviconPath(), publicBaseUrl));
    }

    @Transactional(readOnly = true)
    public Path findCurrentBrandImage(ImageType type) {
        return logoStorage.getPath(imagePath(getCurrentTenant(), type));
    }

    @Transactional(readOnly = true)
    public Path findCurrentLogo() {
        return logoStorage.getPath(getCurrentTenant().getJobPostingLogoPath());
    }

    private Tenant getCurrentTenant() {
        Tenant tenant = tenantRepository.findByDeactivatedFalseAndId(AuthService.getLoggedInUser().getTenantId())
                .orElseThrow(() -> new InternalServerException("Tenant not found: User:" + AuthService.getLoggedInUser().getPublicId()));
        return tenant;
    }

    @Transactional(readOnly = true)
    public Path findLogoByDeactivatedFalseAndPublicId(String tenantPublicId) {
        return findImageByDeactivatedFalseAndPublicId(tenantPublicId, ImageType.JOB_POSTING);
    }

    @Transactional(readOnly = true)
    public Path findImageByDeactivatedFalseAndPublicId(String tenantPublicId, ImageType type) {
        Tenant tenant = tenantRepository.findByDeactivatedFalseAndPublicIdAndType(tenantPublicId, TenantType.CLIENT)
                .orElseThrow(() -> new InternalServerException("Tenant not found: " + tenantPublicId));
        tenantAccessService.assertReadAccess(AuthService.getLoggedInUser(), tenant);
        return logoStorage.getPath(imagePath(tenant, type));
    }

    private String imagePath(Tenant tenant, ImageType type) {
        return switch (type) {
            case JOB_POSTING -> tenant.getJobPostingLogoPath();
            case HEADER -> tenant.getHeaderLogoPath();
            case MENUBAR -> tenant.getMenubarLogoPath();
            case BANNER -> tenant.getBannerPath();
            case EMAIL_HEADER_BANNER -> tenant.getEmailHeaderBannerPath();
            case EMAIL_FOOTER_BANNER -> tenant.getEmailFooterBannerPath();
            case FAVICON -> tenant.getFaviconPath();
            case LOGIN_SIDEBAR -> tenant.getLoginSidebarPath();
        };
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<TenantRes> findAll(AtsPageQuery query) {
        boolean isAdmin = tenantAccessService.isUserInTenantSystemAdminRole(AuthService.getLoggedInUser());
        Page<Tenant> page = isAdmin 
            ? tenantRepository.findAllForTenantAdmin(Set.of(TenantType.CLIENT), query.toPageable()) 
            : tenantRepository.findAllForTenantNonAdmin(TenantType.CLIENT, AuthService.getLoggedInUser().getUserId(), query.toPageable());
        return AtsPageRsp.of(page.map(TenantRes::from));
    }

    /**
     * Get all interview plans for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @return
     */
    @Transactional(readOnly = true)
    public List<TenantResBase> findAllAsList() {
        boolean isAdmin = tenantAccessService.isUserInTenantSystemAdminRole(AuthService.getLoggedInUser());
        List<Tenant> tenants = isAdmin 
            ? tenantRepository.findAllForTenantAdminAsList(Set.of(TenantType.CLIENT, TenantType.OWNER)) 
            : tenantRepository.findAllForTenantNonAdminAsList(TenantType.CLIENT, AuthService.getLoggedInUser().getUserId());
        return tenants.stream().map(TenantResBase::from).toList();
    }
    
    private void assertUniqueWithinAllForCreation(String name) {
        if(tenantRepository.existsByDeactivatedFalseAndName(name)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "tenant");
        }
    }

    private void assertUniqueWithinAllForUpdate(String name, Long tenantId) {
        if(tenantRepository.existsByDeactivatedFalseAndNameAndIdNot(name, tenantId)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "tenant");
        }
    }

}
