package com.deepconnect.ats.auth.service;
import lombok.extern.slf4j.Slf4j;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.deepconnect.ats.auth.dto.ActivationReq;
import com.deepconnect.ats.auth.dto.RegisterReq;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.UnauthorizedException;
import com.deepconnect.ats.common.security.ActivationCodeGenerator;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.common.utils.Validation;

import lombok.RequiredArgsConstructor;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegisterCandidateService {

    private static final Pattern ACTIVATION_PLACEHOLDER =
            Pattern.compile("\\{\\{(BRAND_NAME|ACCOUNT_ACTIVATION_CODE)\\}\\}");

    @Value("${account.activationCodeLength}")
    private Integer activationCodeLength;

    private final UserRepository userRepo;
    private final UserRoleService userRoleService;
    private final EmailTemplateRepository emailTemplateRepository;
    private final TenantSmtpTestService tenantSmtpService;
    private final PasswordEncoderService passwordEncoderService;
    private final UserServiceV2 userService;
    
    @Transactional
    public User register(RegisterReq request, String jobBoardPath) {
        User user = userService.getBasicCandidateForCreation(request.getEmail(), request.getFirstName(), request.getLastName());
        user.setTenantId(TenantType.PUBLIC.getValue());
        user.setActivationCode(ActivationCodeGenerator.generate(activationCodeLength));
        user.setActivationCodeSentDateTime(LocalDateTime.now());
        user.setSalt(BCrypt.gensalt());
        user.setPassword(passwordEncoderService.saltAndHash(request.getPassword()));
        user = userRepo.save(user);
        userRoleService.addUserToRole(RoleType.CANDIDATE, user.getId(), user.getPublicId());

        try{
            this.sendActivationEmail(user.getEmail(), user.getActivationCode(), jobBoardPath);
        } catch (Exception ex) {
            log.error("Failed to send candidate activation email", ex);
            userRepo.deleteUser(user.getEmail());
            throw new EmailSendException(CustomExceptionType.REGISTER_ACTIVATION_EMAIL_FAILURE, user.getEmail());
        }

        return user;
    }

    @Transactional
    public User registerOrLoginGoogle(String email, String firstName, String lastName) {
        firstName = UserServiceV2.normalizeCandidateName(firstName, ValidationFieldType.FIRST_NAME);
        lastName = UserServiceV2.normalizeCandidateName(lastName, ValidationFieldType.LAST_NAME);
        email = email.trim().toLowerCase(Locale.ROOT); 
        Validation.validateLength(ValidationFieldType.EMAIL, 7, 50, email.length());
        
        Optional<User> user = userService.findByEmailIgnoreCase(email);
        if(user.isPresent()) {
            return user.get();
        }

        User newUser = new User();
        newUser.setEmail(email);
        newUser.setFirstName(firstName);
        newUser.setLastName(lastName);
        newUser.setIsGoogleLogin(true);
        newUser.setCreationDateTime(LocalDateTime.now());
        newUser.setActivationDateTime(LocalDateTime.now());
        newUser.setTenantId(TenantType.PUBLIC.getValue());
        newUser = userRepo.saveAndFlush(newUser);
        userRoleService.addUserToRole(RoleType.CANDIDATE, newUser.getId(), newUser.getPublicId());
        return newUser;
    }

    @Transactional
    public void activate(ActivationReq request) {
        User user = userRepo.findByEmailIgnoreCase(request.getEmail().trim().toLowerCase(Locale.ROOT)).orElseThrow(() -> new UnauthorizedException(CustomExceptionType.AUTH_INVALID, request.getEmail()));
        if(user.getDeactivated() == false){
            return;
        }

        if (!user.getActivationCode().equals(request.getActivationCode())) {
            throw new CustomException(CustomExceptionType.AUTH_INVALID_ACTIVATION_CODE);
        }

        user.setDeactivated(false);
        user.setActivationCode(null);
        user.setActivationDateTime(LocalDateTime.now());
        user = userRepo.save(user);
    }

    private void sendActivationEmail(String email, String activationCode, String jobBoardPath) {
        Tenant tenant = userService.resolveCandidateEmailTenant(jobBoardPath);
        var template = emailTemplateRepository.findBrandDefault(tenant.getId(), EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION)
                .or(() -> emailTemplateRepository.findSystemDefault(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION))
                .orElseThrow(() -> new IllegalStateException("No default candidate activation email template configured"));
        Map<String, String> replacements = Map.of(
                "BRAND_NAME", HtmlUtils.htmlEscape(tenant.getName()),
                "ACCOUNT_ACTIVATION_CODE", HtmlUtils.htmlEscape(activationCode));
        Matcher matcher = ACTIVATION_PLACEHOLDER.matcher(template.getContent());
        StringBuffer body = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(body, Matcher.quoteReplacement(replacements.get(matcher.group(1))));
        }
        matcher.appendTail(body);
        var result = tenantSmtpService.sendEmailTemplate(tenant, email, template.getFromEmailAddress(),
                template.getSubject(), body.toString());
        if (!result.sent()) {
            throw new IllegalStateException("Candidate activation email delivery failed: " + result.reason());
        }
    }
    
}
