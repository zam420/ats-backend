package com.deepconnect.ats.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.dto.AcceptInvitationReq;
import com.deepconnect.ats.auth.dto.InvitationTokenReq;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.email.EmailService;
import com.deepconnect.ats.common.email.EmailLocalizationService;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.EmailType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.security.InvitationTokenGenerator;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.service.UserServiceV2;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service
@RequiredArgsConstructor
public class RegisterTenantUserService {

    private static final long INVITATION_VALID_HOURS = 72;
    private static final String APPLICATION_NAME = "RemotePeople";
    private static final Set<String> TENANT_ROLES = Set.of("hra", "rec", "hm", "itv");
    private final UserRepository userRepo;
    private final TenantRepository tenantRepo;
    private final UserRoleService roleRepo;
    private final EmailService emailService;
    private final EmailLocalizationService emailLocalizationService;
    private final PasswordEncoderService passwordEncoderService;
    private final RefreshTokenService refreshTokenService;
    private final UserServiceV2 userService;

    @Value("${ats.invitation.frontend-base-url:}")
    private String frontendBaseUrl;

    @Transactional
    public void invite(InviteUserReq request) {
        User user = userService.getBasicUserObjectForCreation(request.getEmail(), request.getFirstName(), request.getLastName());
        LoggedInUserDetails actor = AuthService.getLoggedInUser();
        Long tenantId = resolveTenant(actor, request.getTenantId());
        user.setTenantId(tenantId);
        String code = request.getRole().trim();
        if (!TENANT_ROLES.contains(code) && !("sa".equals(code) && actor.hasPermission(PermissionType.TENANT_SYSTEM_ADMIN))) {
            throw new InternalServerException(String.format("Invalid role: User: %s, Role: %s", AuthService.getLoggedInUser().getPublicId(), code));
        }
        String token = InvitationTokenGenerator.generate(frontendBaseUrl);
        user.setInvitationTokenHash(hash(token));
        user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(INVITATION_VALID_HOURS));
        userRepo.saveAndFlush(user);
        RoleType role = switch (code) {
            case "sa" -> RoleType.SYSTEM_ADMIN;
            case "hra" -> RoleType.HR_ADMIN;
            case "rec" -> RoleType.RECRUITER;
            case "hm" -> RoleType.HIRING_MANAGER;
            case "itv" -> RoleType.INTERVIEWER;
            default -> throw new InternalServerException(String.format("Invalid role: User: %s, Role: %s", AuthService.getLoggedInUser().getPublicId(), code));
        };
        roleRepo.addUserToRole(role, user.getId(), user.getPublicId());
        try{
            this.sendInvitationEmail(user.getEmail(), token);
        } catch (Exception ex) {
            log.error(ex.getMessage() + ex.getStackTrace().toString());
            userRepo.deleteUser(user.getEmail());
            throw new EmailSendException(CustomExceptionType.REGISTER_INVITATION_EMAIL_FAILURE, user.getEmail());
        }
    }

    @Transactional
    public void resend(String userPublicId) {
        User user = userRepo.findByPublicIdForUpdate(userPublicId)
            .orElseThrow(() -> new InternalServerException(String.format("User not found: User: %s, PublicId: %s", AuthService.getLoggedInUser().getPublicId(), userPublicId)));
        
        tenantRepo.findByDeactivatedFalseAndId(user.getTenantId())
            .orElseThrow(() -> new InternalServerException(String.format("Tenant not found for User: %s, PublicId: %s", AuthService.getLoggedInUser().getPublicId(), userPublicId)));
        
        if (!Boolean.TRUE.equals(user.getDeactivated())
        || Boolean.TRUE.equals(user.getLocked())
        || user.getInvitationTokenHash() == null) {
            throw new InternalServerException(String.format("Invalid account state: User: %s", AuthService.getLoggedInUser().getPublicId()));
        }

        String token = InvitationTokenGenerator.generate(frontendBaseUrl);
        try{
            this.sendInvitationEmail(user.getEmail(), token);
            user.setInvitationTokenHash(hash(token));
            user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(INVITATION_VALID_HOURS));
            userRepo.saveAndFlush(user);
        } catch (Exception ex) {
            log.error(ex.getMessage() + ex.getStackTrace().toString());
            throw new EmailSendException(CustomExceptionType.REGISTER_INVITATION_EMAIL_FAILURE, user.getEmail());
        }
    }

    /**
     * Used to validate token when a newly invited user clicks the invitation link in the email. 
     * Once done, in next step user is asked to set their password. Once the password is set, the acceptInvitation API is called to finalize the invitation process.
     * @param request
     * @return
     */
    @Transactional
    public String validateInvitation(InvitationTokenReq request) {
        return this.validateInvitationToken(request.getToken()).getEmail();
    }

    /**
     * acceptInvitation is the 2nd step after validateInvitation. 
     * When a newly invited user clicks the invitation link in the email, validateInvitation API is called first.
     * Once done, in next step user is asked to set their password. Once the password is set, the acceptInvitation API is called to finalize the invitation process.
     * @param request
     * @return
     */
    @Transactional
    public void acceptInvitation(AcceptInvitationReq request) {
        User user = this.validateInvitationToken(request.getToken());
        user.setPassword(passwordEncoderService.saltAndHash(request.getPassword()));
        user.setDeactivated(false);
        user.setActivationDateTime(LocalDateTime.now());
        user.setInvitationTokenHash(null);
        user.setInvitationExpiresAt(null);
        user.setPasswordResetCode(null);
        user.setPasswordResetCodeSentDateTime(null);
        userRepo.save(user);
        refreshTokenService.deleteByUserId(user.getId());
    }

    private Long resolveTenant(LoggedInUserDetails actor, String tenantPublicId) {
        if (!actor.hasPermission(PermissionType.TENANT_SYSTEM_ADMIN)) {
            return actor.getTenantId();
        }

        if (!StringUtils.hasText(tenantPublicId)) 
            throw new InternalServerException(String.format("Blank tenant: User: %s", AuthService.getLoggedInUser().getPublicId()));

        var tenant = tenantRepo.findByDeactivatedFalseAndPublicId(tenantPublicId)
            .orElseThrow(() -> new InternalServerException(String.format("Tenant not found: User: %s, Tenant: %s", AuthService.getLoggedInUser().getPublicId(), tenantPublicId)));
        
        if (tenant.getType() == TenantType.PUBLIC) 
            throw new InternalServerException(String.format("Public tenant not allowed: User: %s", AuthService.getLoggedInUser().getPublicId()));
        
        return tenant.getId();
    }

    private void sendInvitationEmail(String email, String token) {
        String baseUrl = frontendBaseUrl.endsWith("/") ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1) : frontendBaseUrl;
        String link = baseUrl + "/accept-invitation#" + token;
        var content = emailLocalizationService.getEmailContent(EmailType.ACCOUNT_INVITATION,
                Map.of("invitationLink", link, "applicationName", APPLICATION_NAME, "validHours", INVITATION_VALID_HOURS));
        emailService.sendEmail(email, content.getSubject(), content.getBody());
    }

    private User validateInvitationToken(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) 
            throw new CustomException(CustomExceptionType.AUTH_INVALID_INVITATION_TOKEN);

        User user = userRepo.findByInvitationTokenHash(hash(token))
            .orElseThrow(() -> new CustomException(CustomExceptionType.AUTH_INVALID_INVITATION_TOKEN));
        
        if (!Boolean.TRUE.equals(user.getDeactivated()) 
        || Boolean.TRUE.equals(user.getLocked()) 
        || user.getInvitationExpiresAt() == null
        || !user.getInvitationExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new CustomException(CustomExceptionType.AUTH_EXPIRED_INVITATION_TOKEN);
        }

        return user;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

}
