package com.deepconnect.ats.user.service;

import com.deepconnect.ats.auth.dto.ForgotPasswordReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.dto.ResetPasswordReq;
import com.deepconnect.ats.auth.service.RefreshTokenService;
import com.deepconnect.ats.common.constant.enums.UserType;
import com.deepconnect.ats.common.dto.EnumsExtendedRes;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.common.model.OperatableBaseWithTenantEntity;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.security.ActivationCodeGenerator;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.user.dto.LockUserReq;
import com.deepconnect.ats.user.dto.UnlockUserReq;
import com.deepconnect.ats.user.dto.UpdateUserReq;
import com.deepconnect.ats.user.dto.UserSearchQuery;
import com.deepconnect.ats.user.dto.UserRes;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.user.model.*;
import com.deepconnect.ats.user.repo.*;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.deepconnect.ats.rbac.repo.UserRoleRepository;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.utils.Validation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceV2 {

    private static final Pattern PASSWORD_RESET_PLACEHOLDER = Pattern.compile(
            "\\{\\{(USER_NAME|BRAND_NAME|PASSWORD_RESET_VALIDATION_PERIOD|PASSWORD_RESET_CODE)\\}\\}");

    @Value("${account.passwordResetCodeLength:8}")
    private Integer passwordResetCodeLength;

    @Value("${account.passwordResetCodeValidMinutes:15}")
    private Integer passwordResetCodeValidMinutes;

    private final PasswordEncoderService passwordEncoderService;
    private final RefreshTokenService refreshTokenService;
    private final EmailTemplateRepository emailTemplateRepository;
    private final TenantSmtpTestService tenantSmtpService;
    private final UserRoleService userRoleService;
    private final EnumsResService enumsResService;

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final TenantRepository tenantRepository;

    public List<EnumsExtendedRes> getFilters() {
        return enumsResService.from(this.getAccessibleRoles());
    }

    public User getBasicUserObjectForCreation(String email, String firstName, String lastName) {
        firstName = firstName.trim();
        lastName = lastName.trim();
        Validation.validateLength(ValidationFieldType.FIRST_NAME, 2, 50, firstName.length());
        Validation.validateLength(ValidationFieldType.LAST_NAME, 2, 50, lastName.length());
        return createBasicUser(email, firstName, lastName);
    }

    public User getBasicCandidateForCreation(String email, String firstName, String lastName) {
        firstName = normalizeCandidateName(firstName, ValidationFieldType.FIRST_NAME);
        lastName = normalizeCandidateName(lastName, ValidationFieldType.LAST_NAME);
        return createBasicUser(email, firstName, lastName);
    }

    public static String normalizeCandidateName(String name, ValidationFieldType field) {
        if (!StringUtils.hasText(name)) return null;
        name = name.trim();
        Validation.validateLength(field, 2, 50, name.length());
        return name;
    }

    private User createBasicUser(String email, String firstName, String lastName) {
        email = email.trim().toLowerCase(Locale.ROOT);
        Validation.validateLength(ValidationFieldType.EMAIL, 7, 50, email.length());
        if(userRepository.existsByEmailIgnoreCase(email)){
            throw new CustomException(CustomExceptionType.REGISTER_EMAIL_IN_USE);
        }
        
        User user = new User();
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setCreationDateTime(LocalDateTime.now());
        user.setDeactivated(true);
        return user;
    }
    
    @Transactional
    public String update(UpdateUserReq req) {
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid User Id: User: %s, Process: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        User user = userRepository.findByPublicId(req.getId())
                .orElseThrow(() -> new InternalServerException(String.format("User not found: User: %s, Id: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        assertManagedUser(user);
        
        List<RoleType> accessibleRoles = this.getAccessibleRoles();
        if (!accessibleRoles.contains(req.getRole())) {
            throw new AccessDeniedException("Role cannot be assigned");
        }
    
        user.setFirstName(req.getFirstName().trim());
        user.setLastName(req.getLastName().trim());

        User savedUser = userRepository.save(user);
        
        userRoleRepository.deleteByUserId(savedUser.getId());
        userRoleRepository.flush();
        userRoleService.addUserToRole(req.getRole(), savedUser.getId(), savedUser.getPublicId());

        return savedUser.getPublicId();
    }

    /**
     * Generates a password reset code and emails it. Unknown emails are ignored silently so the
     * endpoint cannot be used to discover which addresses are registered.
     * When a user clicks to initiate a password reset, forgotPassword API is called first.
     * Once done, in next step user is asked to set their password. Once the password is set, the resetPassword API is called to finalize the password reset process.
     * @param request
     * @return
     */
    @Transactional
    public void forgotPassword(ForgotPasswordReq request, String jobBoardPath) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase(Locale.ROOT);
        Optional<User> found = this.findByEmailIgnoreCase(email);
        if (found.isEmpty()) {
            return;
        }
        User user = found.get();
        LocalDateTime sentAt = user.getPasswordResetCodeSentDateTime();
        if (sentAt != null && sentAt.plusMinutes(passwordResetCodeValidMinutes).isAfter(LocalDateTime.now())) {
            return;
        }
        user.setPasswordResetCode(ActivationCodeGenerator.generate(passwordResetCodeLength));
        user.setPasswordResetCodeSentDateTime(LocalDateTime.now());
        user = userRepository.save(user);

        try {
            this.sendPasswordResetEmail(user, jobBoardPath);
        } catch (Exception ex) {
            log.error("Failed to send password reset email", ex);
            user.setPasswordResetCode(null);
            user.setPasswordResetCodeSentDateTime(null);
            userRepository.save(user);
            throw new EmailSendException(CustomExceptionType.AUTH_RESET_EMAIL_FAILURE, user.getEmail());
        }
    }

    /**
     * resetPassword is the 2nd step after forgotPassword. 
     * When a user requests a password reset, forgotPassword API is called first.
     * Once done, in next step user is asked to set their password. Once the password is set, the resetPassword API is called to finalize the password reset process.
     * @param request
     * @return
     */
    @Transactional
    public void resetPassword(ResetPasswordReq request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (request.getNewPassword() == null || request.getNewPassword().isBlank()) {
            throw new IllegalArgumentException("New password must not be blank");
        }
        User user = this.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new CustomException(CustomExceptionType.AUTH_INVALID_RESET_CODE));

        boolean valid = user.getPasswordResetCode() != null
                && request.getResetCode() != null
                && MessageDigest.isEqual(
                        user.getPasswordResetCode().getBytes(StandardCharsets.UTF_8),
                        request.getResetCode().trim().getBytes(StandardCharsets.UTF_8))
                && user.getPasswordResetCodeSentDateTime() != null
                && user.getPasswordResetCodeSentDateTime().plusMinutes(passwordResetCodeValidMinutes).isAfter(LocalDateTime.now());
        if (!valid) {
            throw new CustomException(CustomExceptionType.AUTH_INVALID_RESET_CODE);
        }

        user.setSalt(BCrypt.gensalt());
        user.setPassword(passwordEncoderService.saltAndHash(request.getNewPassword()));
        user.setCredentialsExpired(false);
        user.setModifiedDateTime(LocalDateTime.now());
        // The code is single-use
        user.setPasswordResetCode(null);
        user.setPasswordResetCodeSentDateTime(null);
        userRepository.save(user);
        // Sign the user out everywhere: any existing session may belong to whoever knew the old password
        refreshTokenService.deleteByUserId(user.getId());
    }

    public Tenant resolveCandidateEmailTenant(String jobBoardPath) {
        return (StringUtils.hasText(jobBoardPath)
                ? tenantRepository.findByJobBoardPathAndDeactivatedFalseAndTypeIn(
                        jobBoardPath, Set.of(TenantType.CLIENT, TenantType.OWNER))
                : tenantRepository.findByDeactivatedFalseAndType(TenantType.OWNER))
                .orElseThrow(() -> new IllegalStateException("Candidate email tenant not found"));
    }

    private void sendPasswordResetEmail(User user, String jobBoardPath) {
        boolean candidate = UserType.CANDIDATE.getValue().equals(user.getType())
                || userRepository.findRoleCodesByUserId(user.getId()).contains(RoleType.CANDIDATE.getRoleCode());
        Tenant tenant = candidate ? resolveCandidateEmailTenant(jobBoardPath)
                : tenantRepository.findByDeactivatedFalseAndId(user.getTenantId())
                        .orElseThrow(() -> new IllegalStateException("Password reset email tenant not found"));
        var template = emailTemplateRepository.findBrandDefault(tenant.getId(), EmailTemplateType.PASSWORD_RESET)
                .or(() -> emailTemplateRepository.findSystemDefault(EmailTemplateType.PASSWORD_RESET))
                .orElseThrow(() -> new IllegalStateException("No default password reset email template configured"));
        String name = StringUtils.hasText(user.getName()) ? user.getName() : user.getEmail();
        Map<String, String> replacements = Map.of(
                "USER_NAME", HtmlUtils.htmlEscape(name),
                "BRAND_NAME", HtmlUtils.htmlEscape(tenant.getName()),
                "PASSWORD_RESET_VALIDATION_PERIOD", passwordResetCodeValidMinutes + " minutes",
                "PASSWORD_RESET_CODE", HtmlUtils.htmlEscape(user.getPasswordResetCode()));
        Matcher matcher = PASSWORD_RESET_PLACEHOLDER.matcher(template.getContent());
        StringBuffer body = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(body, Matcher.quoteReplacement(replacements.get(matcher.group(1))));
        }
        matcher.appendTail(body);
        var result = tenantSmtpService.sendEmailTemplate(tenant, user.getEmail(), template.getFromEmailAddress(),
                template.getSubject(), body.toString());
        if (!result.sent()) {
            throw new IllegalStateException("Password reset email delivery failed: " + result.reason());
        }
    }

    @Transactional
    public void lockUser(LockUserReq req) {
        User user = userRepository.findByPublicIdForUpdate(req.getId())
                .orElseThrow(() -> new InternalServerException("User not found"));
        assertManagedUser(user);
        if (Boolean.TRUE.equals(user.getLocked())) return;
        var caller = AuthService.getLoggedInUser();
        user.setLocked(true);
        user.setLockedDateTime(LocalDateTime.now());
        user.setLockedByUserId(caller.getUserId());
        user.setLockedByUserName(caller.getUsername());
        user.setLockReason(StringUtils.hasText(req.getReason()) ? req.getReason().trim() : null);
        userRepository.save(user);
    }

    @Transactional
    public void unlockUser(UnlockUserReq req) {
        User user = userRepository.findByPublicIdForUpdate(req.getId())
                .orElseThrow(() -> new InternalServerException("User not found"));
        assertManagedUser(user);
        user.setLocked(false);
        user.setLockedDateTime(null);
        user.setLockedByUserId(null);
        user.setLockedByUserName(null);
        user.setLockReason(null);
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<UserRes> findAll(AtsPageQuery query, String tenantPublicId, Integer deactivated) {
        return findManagedUsers(query, tenantPublicId, deactivated, false);
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<UserRes> findLocked(AtsPageQuery query, String tenantPublicId) {
        return findManagedUsers(query, tenantPublicId, null, true);
    }

    private AtsPageRsp<UserRes> findManagedUsers(AtsPageQuery query, String tenantPublicId,
            Integer deactivated, boolean lockedOnly) {
        var caller = AuthService.getLoggedInUser();
        Long tenantId = caller.getTenantId();
        boolean isSystemAdmin = caller.hasPermission(PermissionType.TENANT_SYSTEM_ADMIN);
        if (isSystemAdmin) {
            if (tenantPublicId == null || tenantPublicId.isBlank()) {
                return AtsPageRsp.empty();
            }
            var tenant = tenantRepository.findByDeactivatedFalseAndPublicId(tenantPublicId)
                    .orElseThrow(() -> new InternalServerException("Tenant not found"));
            if (tenant.getType() == TenantType.PUBLIC) {
                throw new InternalServerException("Invalid company tenant");
            }
            tenantId = tenant.getId();
        }
        if (deactivated != null && !Set.of(0, 1).contains(deactivated)) {
            throw new IllegalArgumentException("Invalid user status");
        }
        Boolean deactivatedFilter = deactivated == null ? null : deactivated == 1;
        UserSearchQuery filters = query instanceof UserSearchQuery managementQuery
                ? managementQuery : new UserSearchQuery();
        int pageNumber = query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() - 1 : 0;
        int pageSize = query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 10;
        Page<User> page = userRepository.findAll(
                UserManagementSpecification.create(tenantId, deactivatedFilter, lockedOnly, isSystemAdmin, filters),
                PageRequest.of(pageNumber, pageSize));
        Set<Long> userIds = page.getContent().stream().map(User::getId).collect(Collectors.toSet());
        Map<Long, RoleType> roleCodeByUserId = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (Object[] row : userRepository.findRoleCodesByUserIdIn(userIds)) {
                roleCodeByUserId.putIfAbsent((Long) row[0], RoleType.fromRoleCode((String) row[1]));
            }
        }
        return AtsPageRsp.of(page.map(user -> UserRes.from(user, roleCodeByUserId.get(user.getId()))));
    }

    public Optional<User> findByEmailIgnoreCase(String email){
        return userRepository.findByEmailIgnoreCase(email);
    }

    public Optional<User> findByUserId(Long userId){
        return userRepository.findById(userId);
    }

    public List<User> findByUserIdIn(Set<Long> userIds){
        return userRepository.findByIdIn(userIds);
    }

    public HashMap<Long, String> findNameByUserIds(Set<Long> userIds){
        List<User> users = userRepository.findByIdIn(userIds);
        HashMap<Long, String> userIdToFullName = new HashMap<>();
        for(User user : users) {
            userIdToFullName.put(user.getId(), user.getName());
        }
        return userIdToFullName;
    }

    public HashMap<Long, String> getOwnerNamesByIds(List<? extends OperatableBaseWithTenantEntity> entities){
        HashSet<Long> ownerIds = new HashSet<>();
        for(OperatableBaseWithTenantEntity entity : entities) {
            ownerIds.add(entity.getOwnerId());
        }
        return this.findNameByUserIds(ownerIds);
    }

    public Optional<User> findByPublicIdAndDeactivatedFalseAndLockedFalse(String publicId){
        return userRepository.findByPublicIdAndDeactivatedFalseAndLockedFalse(publicId);
    }

    public Set<User> findByPublicIdInAndDeactivatedFalseAndLockedFalse(Set<String> publicIds) {
        return userRepository.findByPublicIdInAndDeactivatedFalseAndLockedFalse(publicIds);
    }

    public Set<String> findRoleCodesByUserId(Long userId) {
       return new HashSet<>(userRepository.findRoleCodesByUserId(userId));
    }

    public Set<String> findRoleCodesByUserPublicId(String userPublicId) {
       return new HashSet<>(userRepository.findRoleCodesByUserPublicId(userPublicId));
    }

    public List<UserSummaryRes> findActiveByRolesForTenant(Set<RoleType> roleTypes) {
        if(CollectionUtils.isEmpty(roleTypes)) return new ArrayList<>();

        Set<String> roleCodes = new HashSet<>();
        for (RoleType roleType : roleTypes) {
            roleCodes.add(roleType.getRoleCode());
        }
        return userRepository.findActiveUsersByTenantAndRoleCodes(AuthService.getLoggedInTenantId(), roleCodes).stream()
                .map(UserSummaryRes::from)
                .collect(Collectors.toList());
    }

    public List<UserSummaryRes> findActiveUsersForTenant() {
        return userRepository.findByTenantIdAndDeactivatedFalseAndLockedFalse(AuthService.getLoggedInTenantId()).stream()
                .map(UserSummaryRes::from)
                .collect(Collectors.toList());
    }

    private void assertManagedUser(User user) {
        var caller = AuthService.getLoggedInUser();
        var tenant = tenantRepository.findByDeactivatedFalseAndId(user.getTenantId())
                .orElseThrow(() -> new AccessDeniedException("User is outside the permitted management scope"));
        if (tenant.getType() == TenantType.PUBLIC) {
            throw new AccessDeniedException("User is outside the permitted management scope");
        }
        if (!caller.hasPermission(PermissionType.TENANT_SYSTEM_ADMIN)
                && (!java.util.Objects.equals(caller.getTenantId(), user.getTenantId())
                    || userRepository.findRoleCodesByUserId(user.getId()).contains("sa"))) {
            throw new AccessDeniedException("User is outside the permitted management scope");
        }
    }

    public List<RoleType> getAccessibleRoles() {
        LoggedInUserDetails actor = AuthService.getLoggedInUser();
        List<RoleType> targetRoles = new ArrayList<>();
        for (RoleType role : RoleType.values()) {
            if (role.getIsTenantRole()) {
                targetRoles.add(role);
            }
            else if (!role.getIsCandidateRole()
            && actor.hasPermission(PermissionType.TENANT_SYSTEM_ADMIN)) {
                targetRoles.add(role);
            }
        }
        return targetRoles;
    }
    
}
