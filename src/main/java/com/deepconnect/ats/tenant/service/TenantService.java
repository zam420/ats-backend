package com.deepconnect.ats.tenant.service;

import org.springframework.stereotype.Service;

import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.utils.Validation;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantRes;
import com.deepconnect.ats.tenant.dto.TenantResBase;
import com.deepconnect.ats.tenant.enums.TenantType;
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
        TenantSmtpReq smtp = req.getSmtpSettings();
        if (smtp != null) {
            plan.setSmtpHost(smtp.getHost().trim());
            plan.setSmtpPort(smtp.getPort());
            plan.setSmtpUsername(smtp.getUsername().trim());
            plan.setSmtpSecurity(smtp.getSecurity());
            if (smtp.getPassword() != null && !smtp.getPassword().isEmpty())
                plan.setSmtpPasswordEncrypted(smtpSecret.encrypt(smtp.getPassword()));
        }
        return tenantRepository.save(plan).getPublicId();
    }

    @Transactional
    public String create(TenantReq req) {
        return create(req, null, null, null);
    }

    @Transactional
    public String create(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinAllForCreation(req.getName());
        if (req.getJobBoardPath() != null && tenantRepository.existsByJobBoardPath(req.getJobBoardPath())) {
            throw new CustomException(CustomExceptionType.DUPLICATE_JOB_BOARD_PATH);
        }
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        tenant.setCreatedByUserId(loggedInUser.getUserId());
        tenant.setCreatedByUserPublicId(loggedInUser.getPublicId());
        tenant.setOwnerId(loggedInUser.getUserId());
        tenant.setOwnerPublicId(loggedInUser.getPublicId());
        validateBoardImages(req, tenant, headerLogo, banner);
        validateSmtp(req, tenant);
        storeImages(tenant, logo, headerLogo, banner);
        return this.save(tenant, req);
    }

    @Transactional
    public String update(TenantReq req) {        
        return update(req, null, null, null);
    }

    @Transactional
    public String update(TenantReq req, MultipartFile logo, MultipartFile headerLogo, MultipartFile banner) {
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid Tenant Id: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        Tenant tenant = tenantRepository.findByDeactivatedFalseAndPublicId(req.getId())
                .orElseThrow(() -> new InternalServerException(String.format("Tenant not found: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        tenantAccessService.assertWriteAccess(loggedInUser, tenant);
        this.assertUniqueWithinAllForUpdate(req.getName(), tenant.getId());
        if (req.getJobBoardPath() != null && tenantRepository.existsByJobBoardPathAndIdNot(req.getJobBoardPath(), tenant.getId())) {
            throw new CustomException(CustomExceptionType.DUPLICATE_JOB_BOARD_PATH);
        }
        validateBoardImages(req, tenant, headerLogo, banner);
        validateSmtp(req, tenant);
        storeImages(tenant, logo, headerLogo, banner);
        return this.save(tenant, req);
    }

    private void validateBoardImages(TenantReq req, Tenant tenant, MultipartFile headerLogo, MultipartFile banner) {
        if (req.getJobBoardPath() != null
                && ((headerLogo == null && tenant.getHeaderLogoPath() == null)
                || (banner == null && tenant.getBannerPath() == null))) {
            throw new CustomException(CustomExceptionType.INVALID_JOB_BOARD_SETUP);
        }
    }

    private void validateSmtp(TenantReq req, Tenant tenant) {
        TenantSmtpReq smtp = req.getSmtpSettings();
        if (smtp != null && (smtp.getPassword() == null || smtp.getPassword().isEmpty())
                && tenant.getSmtpPasswordEncrypted() == null) {
            throw new CustomException(CustomExceptionType.SMTP_PASSWORD_REQUIRED);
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
            case BANNER -> tenant.getBannerPath();
        };
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<TenantRes> findAll(AtsPageQuery query) {
        boolean isAdmin = tenantAccessService.isUserInTenantSystemAdminRole(AuthService.getLoggedInUser());
        Page<Tenant> page = isAdmin 
            ? tenantRepository.findAllForTenantAdmin(Set.of(TenantType.CLIENT, TenantType.OWNER), query.toPageable()) 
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
