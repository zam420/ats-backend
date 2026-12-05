package com.deepconnect.ats.emailtemplates.service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateReq;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplatePlaceholderType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateRes;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateDetailsRes;
import com.deepconnect.ats.emailtemplates.model.EmailTemplateShare;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateShareRepository;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.common.dto.TemplateFiltersRes;
import com.deepconnect.ats.common.enums.AccessType;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.common.utils.Validation;
import org.springframework.beans.factory.annotation.Value;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateFiltersRes;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.jsoup.Jsoup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailTemplateService {

    private static final List<EmailTemplateType> ALL_TEMPLATE_TYPES = List.of(EmailTemplateType.values());
    private static final List<EmailTemplateType> NON_ADMIN_TEMPLATE_TYPES = Arrays.stream(EmailTemplateType.values())
            .filter(type -> !type.requiresAdmin()).toList();

    @Value("${plans.maxRounds}")
    private int maxRounds;

    private final EnumsResService enumsResService;
    private final UserServiceV2 userService;
    private final EmailTemplateAccessService emailTemplateAccessService;

    private final EmailTemplateRepository emailTemplateRepository;
    private final EmailTemplateShareRepository emailTemplateShareRepository;
    private final TenantRepository tenantRepository;

    @Value("${spring.mail.username:}")
    private String systemDefaultEmail;

    private String save(EmailTemplate plan, EmailTemplateReq req, boolean sharedWithUsersChanged, boolean isPublicForTenant, boolean isPublicForAll) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        if(isPublicForAll && isPublicForTenant) {
            throw new InternalServerException(String.format("Cannot specify both isPublicForAll and isPublicForTenant. User: %s, Plan: %s", loggedInUser.getPublicId(), plan.getPublicId()));
        }
        //Shared with users: if both isPublicForTenant and sharedWithUserIds are specified, throw internal server exception
        if(isPublicForTenant && !CollectionUtils.isEmpty(req.getSharedWithUserIds())) {
            throw new InternalServerException(String.format("Cannot specify both isPublicForTenant and sharedWithUserIds. User: %s, Plan: %s", loggedInUser.getPublicId(), plan.getPublicId()));
        }
        assertFromEmailAllowed(req.getFromEmailAddress());
        assertTemplateTypeAndPlaceholders(plan, req, loggedInUser);
        if (Boolean.TRUE.equals(req.getIsDefaultBrandTemplate())
                && (isPublicForAll || plan.getId() == null || req.getEmailTemplateType() == null
                || !req.getEmailTemplateType().requiresAdmin()
                || !loggedInUser.hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN))) {
            throw new InternalServerException("Only email template admins can set an eligible brand template as default while editing");
        }
        if (isPublicForAll) {
            EmailTemplate currentDefault = emailTemplateRepository.findSystemDefaultForUpdate(req.getEmailTemplateType()).orElse(null);
            boolean sameTemplate = currentDefault != null && currentDefault.getId().equals(plan.getId());
            if (Boolean.TRUE.equals(req.getIsDefaultSystemTemplate()) && currentDefault != null && !sameTemplate) {
                currentDefault.setIsDefaultSystemTemplate(false);
                emailTemplateRepository.saveAndFlush(currentDefault);
            }
            plan.setIsDefaultSystemTemplate(Boolean.TRUE.equals(req.getIsDefaultSystemTemplate())
                    || currentDefault == null || sameTemplate);
        } else {
            plan.setIsDefaultSystemTemplate(false);
        }
        boolean eligibleBrandTemplate = !isPublicForAll && plan.getId() != null
                && req.getEmailTemplateType() != null && req.getEmailTemplateType().requiresAdmin();
        boolean defaultBrandTemplate = eligibleBrandTemplate && (req.getIsDefaultBrandTemplate() == null
                ? Boolean.TRUE.equals(plan.getIsDefaultBrandTemplate()) : req.getIsDefaultBrandTemplate());
        if (defaultBrandTemplate) {
            EmailTemplate currentDefault = emailTemplateRepository.findBrandDefaultForUpdate(plan.getTenantId(), req.getEmailTemplateType()).orElse(null);
            if (currentDefault != null && !currentDefault.getId().equals(plan.getId())) {
                currentDefault.setIsDefaultBrandTemplate(false);
                emailTemplateRepository.saveAndFlush(currentDefault);
            }
        }
        plan.setIsDefaultBrandTemplate(defaultBrandTemplate);
        plan.setModifiedByUserId(loggedInUser.getUserId());
        plan.setModifiedByUserPublicId(loggedInUser.getPublicId());
        plan.setName(req.getName().trim());
        plan.setDescription(req.getDescription() == null ? null : req.getDescription().trim());
        plan.setSubject(req.getSubject().trim());
        plan.setContent(req.getContent());
        plan.setFromEmailAddress(req.getFromEmailAddress().trim());
        plan.setEmailTemplateType(req.getEmailTemplateType());
        plan.setIsPublicForAll(isPublicForAll);
        plan.setIsPublicForTenant(isPublicForTenant);
        if(sharedWithUsersChanged){
            plan.setIsSharedWithinTenant(!CollectionUtils.isEmpty(req.getSharedWithUserIds()));
        }
        plan = emailTemplateRepository.save(plan);
        
        if(sharedWithUsersChanged) {
            if(!CollectionUtils.isEmpty(plan.getSharedWithUsers())) {
                emailTemplateShareRepository.deleteByEmailTemplateId(plan.getId());
            }
            if(!CollectionUtils.isEmpty(req.getSharedWithUserIds())){
                Set<User> sharedWithUsers = userService.findByPublicIdInAndDeactivatedFalseAndLockedFalse(req.getSharedWithUserIds());
                List<EmailTemplateShare> sharedWithUserList = new ArrayList<>();
                for(User user : sharedWithUsers) {
                    EmailTemplateShare sharedWithUser = new EmailTemplateShare();
                    sharedWithUser.setEmailTemplateId(plan.getId());
                    sharedWithUser.setEmailTemplatePublicId(plan.getPublicId());
                    sharedWithUser.setUserId(user.getId());
                    sharedWithUser.setUserPublicId(user.getPublicId());
                    sharedWithUserList.add(sharedWithUser);
                }
                emailTemplateShareRepository.saveAll(sharedWithUserList);
            }
        }
        
        return plan.getPublicId();
    }

    @Transactional
    public String create(EmailTemplateReq req) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinTenantForCreation(loggedInUser.getTenantId(), req.getName());
        EmailTemplate plan = new EmailTemplate();
        plan.setCreatedByUserId(loggedInUser.getUserId());
        plan.setCreatedByUserPublicId(loggedInUser.getPublicId());
        plan.setTenantId(loggedInUser.getTenantId());
        if(req.getOwnerId() == null || req.getOwnerId().equals(loggedInUser.getPublicId())) {
            plan.setOwnerId(loggedInUser.getUserId());
            plan.setOwnerPublicId(loggedInUser.getPublicId());
            plan.setOwnerName(loggedInUser.getUsername());
        }
        else {
            setAnotherUserAsOwner(plan, emailTemplateAccessService.getAccessType(loggedInUser, plan), req.getOwnerId());
        }

        return this.save(plan, req, !CollectionUtils.isEmpty(req.getSharedWithUserIds()), req.getIsPublic() == null ? false : req.getIsPublic(), false);
    }

    @Transactional
    public String update(EmailTemplateReq req) {        
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        if (loggedInUser.hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN)) {
            lockTemplateDefaults();
        }
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid Evaluation Plan Id: User: %s, Process: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        EmailTemplate plan = emailTemplateRepository.findByDeactivatedFalseAndPublicId(req.getId())
                .orElseThrow(() -> new InternalServerException(String.format("Evaluation Plan not found: User: %s, Plan: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        if (Boolean.TRUE.equals(plan.getIsPublicForAll())) {
            throw new InternalServerException("System templates must be updated through the system template endpoint");
        }
        this.assertUniqueWithinTenantForUpdate(loggedInUser.getTenantId(), req.getName(), plan.getId());
        emailTemplateAccessService.assertWriteAccess(loggedInUser, plan);
        if(req.getOwnerId() != null && !loggedInUser.getPublicId().equals(req.getOwnerId())){//if the requested owner is not the logged in user, additional checks are needed
            setAnotherUserAsOwner(plan, emailTemplateAccessService.getAccessType(loggedInUser, plan), req.getOwnerId());
        }

        boolean isPublicForTenant = req.getIsPublic() == null ? false : req.getIsPublic();
        boolean sharedWithUsersChanged = false;
        //if previously plan was shared with specific users, but now it's shared with Everyone or None
        if(!CollectionUtils.isEmpty(plan.getSharedWithUsers()) && (isPublicForTenant || CollectionUtils.isEmpty(req.getSharedWithUserIds()))) {
            sharedWithUsersChanged = true;
        }
        else if(!CollectionUtils.isEmpty(req.getSharedWithUserIds())) { //if the request has specific users to share with
            sharedWithUsersChanged = !sharedWithUsersEqual(plan.getSharedWithUsers(), req.getSharedWithUserIds());
        }

        return this.save(plan, req, sharedWithUsersChanged, isPublicForTenant, false);
    }

    /**
     * Creates a new evaluation plan system template.
     * The difference between this and a regular create are:
     * 1. This method calls assertUniqueWithinAll while a regular update calls assertUniqueWithinTenant.
     * 2. This method doesn't allow setting the owner of the evaluation plan, unlike a regular update. It automatically sets the owner to current user.
     * 3. This method always sets isPublicForTentant to false and isPublicForAll to true.
     * @param req
     * @return
     */
    @Transactional
    public String createSystemTemplate(EmailTemplateReq req) {
        lockTemplateDefaults();
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinAllForCreation(req.getName());
        EmailTemplate plan = new EmailTemplate();
        plan.setCreatedByUserId(loggedInUser.getUserId());
        plan.setCreatedByUserPublicId(loggedInUser.getPublicId());
        plan.setTenantId(loggedInUser.getTenantId());
        plan.setOwnerId(loggedInUser.getUserId());
        plan.setOwnerPublicId(loggedInUser.getPublicId());
        plan.setOwnerName(loggedInUser.getUsername());
        return this.save(plan, req, false, false, true);
    }

    /**
     * Updates an existing evaluation plan system template.
     * The difference between this and a regular update are:
     * 1. This method calls assertUniqueWithinAll while a regular update calls assertUniqueWithinTenant.
     * 2. This method doesn't allow changing the owner of the evaluation plan, unlike a regular update.
     * 3. This method always sets isPublicForTentant to false and isPublicForAll to true.
     * @param req
     * @return
     */
    @Transactional
    public String updateSystemTemplate(EmailTemplateReq req) {        
        lockTemplateDefaults();
        if (req.getId() == null) 
            throw new InternalServerException("Invalid Evaluation Plan Id: " + req.getId());

        EmailTemplate plan = emailTemplateRepository.findByDeactivatedFalseAndPublicId(req.getId())
                .orElseThrow(() -> new InternalServerException("Evaluation Plan not found: " + req.getId()));

        if (!Boolean.TRUE.equals(plan.getIsPublicForAll())) {
            throw new InternalServerException("Only system templates can be updated through the system template endpoint");
        }
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinAllForUpdate(req.getName(), plan.getId());
        emailTemplateAccessService.assertWriteAccess(loggedInUser, plan);
        return this.save(plan, req, false, false, true);
    }

    @Transactional
    public void deactivate(String publicId) {
        lockTemplateDefaults();
        EmailTemplate plan = emailTemplateRepository.findByDeactivatedFalseAndPublicId(publicId).orElseThrow(() -> new InternalServerException(String.format("Evaluation Plan not found: User: %s, Plan: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        emailTemplateAccessService.assertWriteAccess(loggedInUser, plan);
        plan.setDeactivated(true);
        plan.setModifiedByUserId(loggedInUser.getUserId());
        plan.setModifiedByUserPublicId(loggedInUser.getPublicId());
        emailTemplateRepository.save(plan);
    }

    private void lockTemplateDefaults() {
        if (emailTemplateRepository.lockTemplateDefaults().isEmpty()) {
            throw new InternalServerException("Email template default lock is missing; apply the email template migration");
        }
    }

    @Transactional(readOnly = true)
    public EmailTemplateDetailsRes findByPublicIdForTenant(String publicId) {
        //EmailTemplate plan = emailTemplateRepository.findByPublicIdAndTenantIdAndDeactivatedFalse(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException("Evaluation plan not found: " + publicId));
        EmailTemplate plan = emailTemplateRepository.findByPublicIdAndDeactivatedFalse(publicId).orElseThrow(() -> new InternalServerException("Evaluation plan not found: " + publicId));
        emailTemplateAccessService.assertReadAccess(AuthService.getLoggedInUser(), plan);
        return localizeTemplateType(EmailTemplateDetailsRes.from(plan));
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<EmailTemplateRes> findAll(AtsPageQuery query) {
        boolean isAdmin = emailTemplateAccessService.isUserInInterviewPlanAdminRole(AuthService.getLoggedInUser());
        Page<EmailTemplate> page = isAdmin 
            ? emailTemplateRepository.findAllForTenantAdmin(AuthService.getLoggedInTenantId(), query.toPageable()) 
            : emailTemplateRepository.findAllForTenantNonAdmin(AuthService.getLoggedInTenantId(), AuthService.getLoggedInUser().getUserId(), NON_ADMIN_TEMPLATE_TYPES, query.toPageable());
        return this.getResponseFromPage(page);
    }

    /**
     * Get all interview plans for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @return
     */
    @Transactional(readOnly = true)
    public List<EmailTemplateRes> findAllAsList() {
        boolean isAdmin = emailTemplateAccessService.isUserInInterviewPlanAdminRole(AuthService.getLoggedInUser());
        List<EmailTemplate> plans = isAdmin 
            ? emailTemplateRepository.findAllForTenantAdminAsList(AuthService.getLoggedInTenantId()) 
            : emailTemplateRepository.findAllForTenantNonAdminAsList(AuthService.getLoggedInTenantId(), AuthService.getLoggedInUser().getUserId());
        return plans.stream().map(EmailTemplateRes::from).map(this::localizeTemplateType).toList();
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<EmailTemplateRes> findAllSystemTemplates(AtsPageQuery query) {
        return this.getResponseFromPage(emailTemplateRepository.findByDeactivatedFalseAndIsPublicForAllTrue(
                visibleTemplateTypes(AuthService.getLoggedInUser()), query.toPageable()));
    }

    /**
     * Get all interview plans that are shared with current user or shared with all users
     * Only accessible to Evaluation Plan Templates Admins (permission code: ipta).
     * @param query the pagination and status filter query
     * @return a paginated response containing interview plans for the tenant
     */
    @Transactional(readOnly = true)
    public AtsPageRsp<EmailTemplateRes> findAllSharedWithUser(AtsPageQuery query) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        return this.getResponseFromPage(emailTemplateRepository.findPublicOrSharedForTenant(loggedInUser.getTenantId(), loggedInUser.getUserId(),
                visibleTemplateTypes(loggedInUser), query.toPageable()));
    }

    /**
     * Get all interview plans for the specified plan owner. 
     * Only accessible to Evaluation Plan Templates Admins (permission code: ipta).
     * @param query the pagination and status filter query
     * @return a paginated response containing interview plans for the tenant
     */
    @Transactional(readOnly = true)
    public AtsPageRsp<EmailTemplateRes> findAllForPlanOwner(AtsPageQuery query) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        return this.getResponseFromPage(emailTemplateRepository.findByDeactivatedFalseAndTenantIdAndOwnerId(loggedInUser.getTenantId(), loggedInUser.getUserId(),
                visibleTemplateTypes(loggedInUser), query.toPageable()));
    }

    private List<EmailTemplateType> visibleTemplateTypes(LoggedInUserDetails user) {
        return user.hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN) ? ALL_TEMPLATE_TYPES : NON_ADMIN_TEMPLATE_TYPES;
    }

    private void setAnotherUserAsOwner(EmailTemplate plan, AccessType loggedInUserAccessType, String ownerId) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        if(loggedInUserAccessType != AccessType.TENANT_ADMIN && loggedInUserAccessType != AccessType.SYSTEM_ADMIN) {
            throw new InternalServerException("Attempt to set another user as owner without permission by " + loggedInUser.getPublicId());
        }

        User user = userService.findByPublicIdAndDeactivatedFalseAndLockedFalse(ownerId).orElseThrow(() -> new InternalServerException("Owner not found: " + ownerId));
        if(!user.getTenantId().equals(loggedInUser.getTenantId())) {
            throw new InternalServerException("Owner must belong to the same tenant as the logged in user. Owner: " + ownerId + ", Request by: " + loggedInUser.getPublicId());
        }
        plan.setOwnerId(user.getId());
        plan.setOwnerPublicId(user.getPublicId());
        plan.setOwnerName(user.getName());
    }

    /**
     * Checks if the existing shared users are equal to the incoming set of user IDs.
     * @param existing the list of existing shared users
     * @param userIdsIncoming the set of incoming user IDs to compare against
     * @return true if the existing shared users match the incoming set of user IDs, false otherwise
     */
    private boolean sharedWithUsersEqual(List<EmailTemplateShare> existing, Set<String> userIdsIncoming) {
        List<EmailTemplateShare> a = existing == null ? List.of() : existing;
        if (a.size() != userIdsIncoming.size())
            return false;
        for (EmailTemplateShare planSharedWithUser : a) {
            if (!userIdsIncoming.contains(planSharedWithUser.getUserPublicId()))
                return false;
        }
        
        return true;
    }

    private void assertUniqueWithinTenantForCreation(Long tenantId, String name) {
        if(emailTemplateRepository.existsByDeactivatedFalseAndTenantIdAndName(tenantId, name)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME_WITHIN_TENANT, "evaluation plan");
        }
    }

    private void assertUniqueWithinTenantForUpdate(Long tenantId, String name, Long planId) {
        if(emailTemplateRepository.existsByDeactivatedFalseAndTenantIdAndNameAndIdNot(tenantId, name, planId)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME_WITHIN_TENANT, "evaluation plan");
        }
    }

    private void assertUniqueWithinAllForCreation(String name) {
        if(emailTemplateRepository.existsByDeactivatedFalseAndName(name)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "evaluation plan");
        }
    }

    private void assertUniqueWithinAllForUpdate(String name, Long planId) {
        if(emailTemplateRepository.existsByDeactivatedFalseAndNameAndIdNot(name, planId)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "evaluation plan" );
        }
    }

    public Optional<EmailTemplate> findByDeactivatedFalseAndPublicId(String publicId) {
        return emailTemplateRepository.findByDeactivatedFalseAndPublicId(publicId);
    }

    @Transactional(readOnly = true)
    public EmailTemplateFiltersRes getFilters() {
        boolean isAdmin = AuthService.getLoggedInUser().hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN);
        List<EmailTemplateType> types = Arrays.stream(EmailTemplateType.values())
                .filter(type -> isAdmin || !type.requiresAdmin())
                .toList();
        return new EmailTemplateFiltersRes(userService.findActiveUsersForTenant(), systemDefaultEmail,
                getTenantSmtpAddresses(), enumsResService.from(types),
                enumsResService.from(EmailTemplatePlaceholderType.values()));
    }

    private void assertTemplateTypeAndPlaceholders(EmailTemplate template, EmailTemplateReq req, LoggedInUserDetails user) {
        EmailTemplateType type = req.getEmailTemplateType();
        if (((type != null && type.requiresAdmin())
                || (template.getEmailTemplateType() != null && template.getEmailTemplateType().requiresAdmin()))
                && !user.hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN)) {
            throw new InternalServerException(String.format("Lacking permission: user %s cannot modify template %s ", AuthService.getLoggedInUser().getPublicId(), template.getPublicId()));
        }
        if (type == null || !type.requiresAdmin()) return;
        String text = Jsoup.parseBodyFragment(req.getContent()).body().wholeText().replace('\u00a0', ' ');
        var localization = enumsResService.getLocalizationService();
        List<String> missing = type.getRequiredPlaceholders().stream()
                .filter(placeholder -> !text.contains("{{" + placeholder.getCode() + "}}"))
                .map(placeholder -> localization.getLocalizedString(placeholder.getKey()))
                .toList();
        if (!missing.isEmpty()) {
            throw new CustomException(CustomExceptionType.EMAIL_TEMPLATE_PLACEHOLDERS_REQUIRED,
                    String.join(", ", missing));
        }
    }

    private List<String> getTenantSmtpAddresses() {
        Long tenantId = AuthService.getLoggedInTenantId();
        if (tenantId == null) return List.of();
        return tenantRepository.findByDeactivatedFalseAndId(tenantId)
                .map(t -> t.getSmtpAccounts().stream().map(TenantSmtpAccount::getUsername).toList())
                .orElse(List.of());
    }

    private void assertFromEmailAllowed(String fromEmail) {
        String candidate = fromEmail == null ? "" : fromEmail.trim();
        boolean allowed = candidate.equalsIgnoreCase(systemDefaultEmail)
                || getTenantSmtpAddresses().stream().anyMatch(candidate::equalsIgnoreCase);
        if (!allowed) {
            throw new CustomException(CustomExceptionType.EMAIL_TEMPLATE_FROM_NOT_ALLOWED, candidate);
        }
    }

    private AtsPageRsp<EmailTemplateRes> getResponseFromPage(Page<EmailTemplate> page) {
        return AtsPageRsp.of(page.map(EmailTemplateRes::from).map(this::localizeTemplateType));
    }

    private <T extends EmailTemplateRes> T localizeTemplateType(T response) {
        if (response.getEmailTemplateType() != null) {
            response.setEmailTemplateTypeName(enumsResService.getLocalizationService()
                    .getLocalizedString(response.getEmailTemplateType().getKey()));
        }
        return response;
    }

}
