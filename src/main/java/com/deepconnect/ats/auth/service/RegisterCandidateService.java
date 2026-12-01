package com.deepconnect.ats.auth.service;
import lombok.extern.slf4j.Slf4j;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.dto.ActivationReq;
import com.deepconnect.ats.auth.dto.RegisterReq;
import com.deepconnect.ats.common.email.EmailService;
import com.deepconnect.ats.common.email.EmailContent;
import com.deepconnect.ats.common.email.EmailLocalizationService;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.EmailType;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.UnauthorizedException;
import com.deepconnect.ats.common.security.ActivationCodeGenerator;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.common.utils.Validation;

import lombok.RequiredArgsConstructor;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegisterCandidateService {

    @Value("${account.activationCodeLength}")
    private Integer activationCodeLength;

    @Value("${ats.invitation.frontend-base-url:}")
    private String frontendBaseUrl;
    
    private final UserRepository userRepo;
    private final UserRoleService userRoleService;
    private final EmailService emailService;
    private final EmailLocalizationService emailLocalizationService;
    private final PasswordEncoderService passwordEncoderService;
    private final UserServiceV2 userService;
    
    @Transactional
    public User register(RegisterReq request) {
        User user = userService.getBasicUserObjectForCreation(request.getEmail(), request.getFirstName(), request.getLastName());
        user.setTenantId(TenantType.PUBLIC.getValue());
        user.setActivationCode(ActivationCodeGenerator.generate(activationCodeLength));
        user.setActivationCodeSentDateTime(LocalDateTime.now());
        user.setSalt(BCrypt.gensalt());
        user.setPassword(passwordEncoderService.saltAndHash(request.getPassword()));
        user = userRepo.save(user);
        userRoleService.addUserToRole(RoleType.CANDIDATE, user.getId(), user.getPublicId());

        try{
            this.sendActivationEmail(user.getEmail(), user.getActivationCode());
        } catch (Exception ex) {
            userRepo.deleteUser(user.getEmail());
            throw new EmailSendException(CustomExceptionType.REGISTER_ACTIVATION_EMAIL_FAILURE, user.getEmail());
        }

        return user;
    }

    @Transactional
    public User registerOrLoginGoogle(String email, String firstName, String lastName) {
        firstName = firstName.trim();
        lastName = lastName.trim();
        email = email.trim().toLowerCase(Locale.ROOT); 
        Validation.validateLength(ValidationFieldType.FIRST_NAME, 2, 50, firstName.length());
        Validation.validateLength(ValidationFieldType.LAST_NAME, 2, 50, lastName.length());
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

    private void sendActivationEmail(String email, String activationCode){
        HashMap<String, Object> emailContextVariables = new HashMap<>();
        //emailContextVariables.put("userName", userName);
        emailContextVariables.put("activationCode", activationCode);
        EmailContent emailContent = emailLocalizationService.getEmailContent(EmailType.ACCOUNT_ACTIVATION, emailContextVariables);
        emailService.sendEmail(email, emailContent.getSubject(), emailContent.getBody());
    }
    
}
