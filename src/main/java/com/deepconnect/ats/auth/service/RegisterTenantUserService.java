package com.deepconnect.ats.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;

import com.deepconnect.ats.auth.dto.AcceptInvitationReq;
import com.deepconnect.ats.auth.dto.InvitationTokenReq;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.security.InvitationTokenGenerator;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.service.UserServiceV2;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service
@RequiredArgsConstructor
public class RegisterTenantUserService {

    @Value("${account.invitationValidHours:72}")
    private long invitationValidHours;
    
    private static final Pattern INVITATION_PLACEHOLDER = Pattern.compile(
            "\\{\\{(USER_NAME|BRAND_NAME|USER_INVITATION_VALIDATION_PERIOD|INVITATION_LINK)\\}\\}");
    private final UserRepository userRepo;
    private final TenantRepository tenantRepo;
    private final UserRoleService roleRepo;
    private final EmailTemplateRepository emailTemplateRepo;
    private final TenantSmtpTestService tenantSmtpService;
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
        List<RoleType> accessibleRoles = userService.getAccessibleRoles();
        if (!accessibleRoles.contains(request.getRole())) {
            throw new AccessDeniedException("Role cannot be assigned");
        }
        String token = InvitationTokenGenerator.generate(frontendBaseUrl);
        user.setInvitationTokenHash(hash(token));
        user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(invitationValidHours));
        userRepo.saveAndFlush(user);
        roleRepo.addUserToRole(request.getRole(), user.getId(), user.getPublicId());
        try{
            Tenant tenant = tenantRepo.findByDeactivatedFalseAndId(tenantId)
                    .orElseThrow(() -> new InternalServerException("Invitation tenant not found"));
            this.sendInvitationEmail(user, tenant, token);
        } catch (Exception ex) {
            log.error("Failed to send user invitation", ex);
            userRepo.deleteUser(user.getEmail());
            throw new EmailSendException(CustomExceptionType.REGISTER_INVITATION_EMAIL_FAILURE, user.getEmail());
        }
    }

    @Transactional
    public void resend(String userPublicId) {
        User user = userRepo.findByPublicIdForUpdate(userPublicId)
            .orElseThrow(() -> new InternalServerException(String.format("User not found: User: %s, PublicId: %s", AuthService.getLoggedInUser().getPublicId(), userPublicId)));
        
        Tenant tenant = tenantRepo.findByDeactivatedFalseAndId(user.getTenantId())
            .orElseThrow(() -> new InternalServerException(String.format("Tenant not found for User: %s, PublicId: %s", AuthService.getLoggedInUser().getPublicId(), userPublicId)));
        
        if (!Boolean.TRUE.equals(user.getDeactivated())
        || Boolean.TRUE.equals(user.getLocked())
        || user.getInvitationTokenHash() == null) {
            throw new InternalServerException(String.format("Invalid account state: User: %s", AuthService.getLoggedInUser().getPublicId()));
        }

        String token = InvitationTokenGenerator.generate(frontendBaseUrl);
        try{
            this.sendInvitationEmail(user, tenant, token);
            user.setInvitationTokenHash(hash(token));
            user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(invitationValidHours));
            userRepo.saveAndFlush(user);
        } catch (Exception ex) {
            log.error("Failed to resend user invitation", ex);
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

    private void sendInvitationEmail(User user, Tenant tenant, String token) {
        var template = emailTemplateRepo.findBrandDefault(tenant.getId(), EmailTemplateType.USER_INVITATION)
                .or(() -> emailTemplateRepo.findSystemDefault(EmailTemplateType.USER_INVITATION))
                .orElseThrow(() -> new IllegalStateException("No default user invitation email template configured"));
        String baseUrl = frontendBaseUrl.replaceAll("/+$", "");
        String brandPath = StringUtils.hasText(tenant.getJobBoardPath())
                ? "/" + tenant.getJobBoardPath().replaceAll("^/+|/+$", "") : "";
        String link = baseUrl + brandPath + "/accept-invitation#" + token;
        Map<String, String> replacements = Map.of(
                "USER_NAME", HtmlUtils.htmlEscape(user.getName()),
                "BRAND_NAME", HtmlUtils.htmlEscape(tenant.getName()),
                "USER_INVITATION_VALIDATION_PERIOD", invitationValidHours + " hours",
                "INVITATION_LINK", HtmlUtils.htmlEscape(link));
        String content = template.getContent();
        Set<Integer> linkTextOffsets = invitationLinkTextOffsets(content);
        Matcher matcher = INVITATION_PLACEHOLDER.matcher(content);
        StringBuffer body = new StringBuffer();
        while (matcher.find()) {
            String replacement = replacements.get(matcher.group(1));
            if (linkTextOffsets.contains(matcher.start())) {
                replacement = "<a href=\"" + replacement + "\">" + replacement + "</a>";
            }
            matcher.appendReplacement(body, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(body);
        var result = tenantSmtpService.sendEmailTemplate(tenant, user.getEmail(), template.getFromEmailAddress(),
                template.getSubject(), body.toString());
        if (!result.sent()) {
            throw new IllegalStateException("Invitation email delivery failed: " + result.reason());
        }
    }

    private Set<Integer> invitationLinkTextOffsets(String content) {
        String placeholder = "{{INVITATION_LINK}}";
        Set<Integer> offsets = new HashSet<>();
        // Track source positions to preserve the original markup and existing links.
        var document = Parser.htmlParser().setTrackPosition(true).parseInput(content, "");
        document.nodeStream(TextNode.class).forEach(node -> {
            if (!(node.parent() instanceof Element parent)
                    || parent.closest("a, script, style, textarea, title") != null) return;
            var range = node.sourceRange();
            if (!range.isTracked()) {
                if (node.getWholeText().contains(placeholder)) {
                    throw new IllegalStateException("Cannot locate invitation link placeholder in template");
                }
                return;
            }
            int position = content.indexOf(placeholder, range.startPos());
            while (position >= 0 && position + placeholder.length() <= range.endPos()) {
                offsets.add(position);
                position = content.indexOf(placeholder, position + placeholder.length());
            }
        });
        return offsets;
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
