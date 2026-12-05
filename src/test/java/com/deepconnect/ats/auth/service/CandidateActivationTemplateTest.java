package com.deepconnect.ats.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.deepconnect.ats.auth.controller.AuthController;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.RegisterReq;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.common.exception.ValidationException;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

@ExtendWith(MockitoExtension.class)
class CandidateActivationTemplateTest {
    @Mock UserRepository users;
    @Mock UserRoleService roles;
    @Mock EmailTemplateRepository templates;
    @Mock TenantRepository tenants;
    @Mock TenantSmtpTestService smtp;
    @Mock PasswordEncoderService passwords;
    UserServiceV2 userService;
    RegisterCandidateService service;

    @BeforeEach
    void setUp() {
        userService = new UserServiceV2(passwords, null, templates, smtp, roles, null, users, null, tenants);
        service = new RegisterCandidateService(users, roles, templates, smtp, passwords, userService);
        ReflectionTestUtils.setField(service, "activationCodeLength", 8);
    }

    private void stubRegistration() {
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            user.setPublicId("candidate");
            return user;
        });
    }

    private Tenant tenant(long id, String name) {
        Tenant tenant = new Tenant();
        tenant.setId(id);
        tenant.setName(name);
        return tenant;
    }

    private EmailTemplate template(String content) {
        EmailTemplate template = new EmailTemplate();
        template.setSubject("Activation subject");
        template.setFromEmailAddress("sender@example.test");
        template.setContent(content);
        return template;
    }

    private RegisterReq request() {
        return new RegisterReq("password123", " Candidate@example.test ", null, null);
    }

    @Test
    void brandedRegistrationUsesBrandTemplateAndReplacesEachPlaceholderSafely() {
        stubRegistration();
        Tenant brand = tenant(30L, "Acme & {{ACCOUNT_ACTIVATION_CODE}}");
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn("acme", Set.of(TenantType.CLIENT, TenantType.OWNER)))
                .thenReturn(Optional.of(brand));
        when(templates.findBrandDefault(30L, EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{BRAND_NAME}} "
                        + "{{ACCOUNT_ACTIVATION_CODE}} {{ACCOUNT_ACTIVATION_CODE}}")));
        when(smtp.sendEmailTemplate(eq(brand), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        User user = service.register(request(), "acme");

        assertNull(user.getFirstName());
        assertNull(user.getLastName());
        assertEquals(TenantType.PUBLIC.getValue(), user.getTenantId());
        verify(roles).addUserToRole(RoleType.CANDIDATE, 42L, "candidate");
        verify(smtp).sendEmailTemplate(brand, "candidate@example.test", "sender@example.test", "Activation subject",
                "Acme &amp; {{ACCOUNT_ACTIVATION_CODE}} Acme &amp; {{ACCOUNT_ACTIVATION_CODE}} "
                        + user.getActivationCode() + " " + user.getActivationCode());
        verify(templates, never()).findSystemDefault(any());
        verify(tenants, never()).findByDeactivatedFalseAndType(TenantType.OWNER);
    }

    @Test
    void unbrandedRegistrationUsesOwnerAndSystemDefault() {
        stubRegistration();
        Tenant owner = tenant(20L, "Owner");
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        when(templates.findSystemDefault(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{ACCOUNT_ACTIVATION_CODE}}")));
        when(smtp.sendEmailTemplate(eq(owner), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        User user = service.register(request(), null);

        verify(templates).findBrandDefault(20L, EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION);
        verify(smtp).sendEmailTemplate(owner, user.getEmail(), "sender@example.test", "Activation subject",
                "Owner " + user.getActivationCode());
    }

    @Test
    void registrationHttpRoutesSelectBrandFromPathOrOwnerWhenAbsent() throws Exception {
        stubRegistration();
        Tenant brand = tenant(30L, "Brand");
        Tenant owner = tenant(20L, "Owner");
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn("acme", Set.of(TenantType.CLIENT, TenantType.OWNER)))
                .thenReturn(Optional.of(brand));
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        when(templates.findBrandDefault(anyLong(), eq(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION)))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{ACCOUNT_ACTIVATION_CODE}}")));
        when(smtp.sendEmailTemplate(any(Tenant.class), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        AuthService auth = mock(AuthService.class);
        doReturn(ResponseEntity.ok().build()).when(auth).login(any());
        var mvc = MockMvcBuilders.standaloneSetup(new AuthController(
                userService, auth, mock(RegisterTenantUserService.class), service, mock(TenantService.class))).build();
        String body = "{\"email\":\"candidate@example.test\",\"password\":\"password123\"}";

        mvc.perform(post("/api/auth/register/acme").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(smtp).sendEmailTemplate(eq(brand), eq("candidate@example.test"), eq("sender@example.test"),
                eq("Activation subject"), matches("Brand .{8}"));
        verify(smtp).sendEmailTemplate(eq(owner), eq("candidate@example.test"), eq("sender@example.test"),
                eq("Activation subject"), matches("Owner .{8}"));
        verify(auth, times(2)).login(any());
    }

    @Test
    void invalidBrandDoesNotFallBackOrSend() {
        stubRegistration();
        assertThrows(EmailSendException.class, () -> service.register(request(), "missing"));
        verify(tenants).findByJobBoardPathAndDeactivatedFalseAndTypeIn("missing", Set.of(TenantType.CLIENT, TenantType.OWNER));
        verify(tenants, never()).findByDeactivatedFalseAndType(TenantType.OWNER);
        verifyNoInteractions(templates, smtp);
        verify(users).deleteUser("candidate@example.test");
    }

    @Test
    void missingTemplateAndDeliveryFailureFailRegistration() {
        stubRegistration();
        Tenant owner = tenant(20L, "Owner");
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        assertThrows(EmailSendException.class, () -> service.register(request(), null));
        verifyNoInteractions(smtp);

        when(templates.findSystemDefault(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION))
                .thenReturn(Optional.of(template("{{ACCOUNT_ACTIVATION_CODE}}")));
        when(smtp.sendEmailTemplate(eq(owner), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(false, "delivery failed"));
        assertThrows(EmailSendException.class, () -> service.register(request(), null));
        verify(users, times(2)).deleteUser("candidate@example.test");
    }

    @Test
    void candidateNamesAreOptionalButSuppliedNamesAreValidatedAndTenantNamesRemainRequired() throws Exception {
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        RegisterReq generic = mapper.readValue(
                "{\"email\":\"candidate@example.test\",\"password\":\"password123\"}", RegisterReq.class);
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(generic).isEmpty());
            generic.setFirstName("");
            generic.setLastName(" ");
            assertTrue(validator.validate(generic).isEmpty());
            var invitation = new InviteUserReq(null, null, "candidate@example.test", RoleType.RECRUITER, null);
            assertTrue(validator.validate(invitation).stream().anyMatch(v -> v.getPropertyPath().toString().equals("firstName")));
            assertTrue(validator.validate(invitation).stream().anyMatch(v -> v.getPropertyPath().toString().equals("lastName")));
        }
        User withoutNames = userService.getBasicCandidateForCreation("candidate@example.test", "", " ");
        assertNull(withoutNames.getFirstName());
        assertNull(withoutNames.getLastName());
        assertThrows(ValidationException.class, () -> userService.getBasicCandidateForCreation("candidate@example.test", " X ", null));
    }

    @Test
    void googleCandidateCanRegisterWithoutNames() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            user.setPublicId("candidate");
            return user;
        });

        User user = service.registerOrLoginGoogle(" Candidate@example.test ", null, " ");

        assertNull(user.getFirstName());
        assertNull(user.getLastName());
        assertEquals("candidate@example.test", user.getEmail());
        verify(roles).addUserToRole(RoleType.CANDIDATE, 42L, "candidate");
        verifyNoInteractions(templates, smtp, tenants);
    }
}
