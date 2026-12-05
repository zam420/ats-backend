package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.deepconnect.ats.auth.controller.AuthController;
import com.deepconnect.ats.auth.dto.ForgotPasswordReq;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.RegisterCandidateService;
import com.deepconnect.ats.auth.service.RegisterTenantUserService;
import com.deepconnect.ats.common.constant.enums.UserType;
import com.deepconnect.ats.common.exception.EmailSendException;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

@ExtendWith(MockitoExtension.class)
class UserPasswordResetTest {
    @Mock UserRepository users;
    @Mock EmailTemplateRepository templates;
    @Mock TenantRepository tenants;
    @Mock TenantSmtpTestService smtp;
    @InjectMocks UserServiceV2 service;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "passwordResetCodeLength", 8);
        ReflectionTestUtils.setField(service, "passwordResetCodeValidMinutes", 15);
    }

    @Test
    void recentResetRequestKeepsExistingCodeAndDoesNotSendEmail() {
        User user = new User();
        user.setPasswordResetCode("existing");
        LocalDateTime sentAt = LocalDateTime.now().minusMinutes(1);
        user.setPasswordResetCodeSentDateTime(sentAt);
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));

        service.forgotPassword(new ForgotPasswordReq(" User@example.com "), null);

        assertEquals("existing", user.getPasswordResetCode());
        assertEquals(sentAt, user.getPasswordResetCodeSentDateTime());
        verify(users, never()).save(any());
        verifyNoInteractions(smtp, templates, tenants);
    }

    @Test
    void expiredOrMissingTimestampGeneratesAndSendsNewCode() {
        Tenant tenant = tenant(10L, "Brand");
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(templates.findBrandDefault(10L, EmailTemplateType.PASSWORD_RESET))
                .thenReturn(Optional.of(template("Code {{PASSWORD_RESET_CODE}}")));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        for (LocalDateTime sentAt : new LocalDateTime[] { null, LocalDateTime.now().minusMinutes(16) }) {
            User user = user(10L);
            user.setPasswordResetCode("old");
            user.setPasswordResetCodeSentDateTime(sentAt);
            when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
            when(users.save(user)).thenReturn(user);

            service.forgotPassword(new ForgotPasswordReq("user@example.com"), null);

            assertNotEquals("old", user.getPasswordResetCode());
            assertNotNull(user.getPasswordResetCodeSentDateTime());
        }
        verify(smtp, times(2)).sendEmailTemplate(eq(tenant), eq("user@example.com"),
                eq("sender@example.com"), eq("Subject"), matches("Code .{8}"));
    }

    @Test
    void brandTemplateReplacesEveryPlaceholderWithoutInterpretingUserValues() {
        User user = user(10L);
        user.setFirstName("Ada &");
        user.setLastName("{{BRAND_NAME}}");
        Tenant tenant = tenant(10L, "Brand <One>");
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        String text = "{{USER_NAME}} {{USER_NAME}} {{BRAND_NAME}} {{BRAND_NAME}} "
                + "{{PASSWORD_RESET_VALIDATION_PERIOD}} {{PASSWORD_RESET_VALIDATION_PERIOD}} "
                + "{{PASSWORD_RESET_CODE}} {{PASSWORD_RESET_CODE}}";
        when(templates.findBrandDefault(10L, EmailTemplateType.PASSWORD_RESET)).thenReturn(Optional.of(template(text)));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null);

        var body = ArgumentCaptor.forClass(String.class);
        verify(smtp).sendEmailTemplate(eq(tenant), eq(user.getEmail()), eq("sender@example.com"), eq("Subject"), body.capture());
        assertEquals("Ada &amp; {{BRAND_NAME}} Ada &amp; {{BRAND_NAME}} Brand &lt;One&gt; Brand &lt;One&gt; "
                + "15 minutes 15 minutes " + user.getPasswordResetCode() + " " + user.getPasswordResetCode(), body.getValue());
        verify(templates, never()).findSystemDefault(any());
    }

    @Test
    void candidateUsesOwnerTenantAndSystemDefaultWithEmailAsNameFallback() {
        User user = user(1L);
        user.setType(UserType.CANDIDATE.getValue());
        Tenant owner = tenant(20L, "Owner");
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        when(templates.findSystemDefault(EmailTemplateType.PASSWORD_RESET)).thenReturn(Optional.of(
                template("{{USER_NAME}} {{BRAND_NAME}} {{PASSWORD_RESET_CODE}} {{PASSWORD_RESET_VALIDATION_PERIOD}}")));
        when(smtp.sendEmailTemplate(eq(owner), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null);

        verify(templates).findBrandDefault(20L, EmailTemplateType.PASSWORD_RESET);
        verify(smtp).sendEmailTemplate(owner, user.getEmail(), "sender@example.com", "Subject",
                "user@example.com Owner " + user.getPasswordResetCode() + " 15 minutes");
        verify(tenants, never()).findByDeactivatedFalseAndId(anyLong());
    }

    @Test
    void candidateRoleAlsoUsesOwnerBrandTemplate() {
        User user = user(1L);
        Tenant owner = tenant(20L, "Owner");
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(users.findRoleCodesByUserId(user.getId())).thenReturn(java.util.List.of("cdt"));
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        when(templates.findBrandDefault(20L, EmailTemplateType.PASSWORD_RESET))
                .thenReturn(Optional.of(template("{{BRAND_NAME}}")));
        when(smtp.sendEmailTemplate(eq(owner), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null);
        verify(smtp).sendEmailTemplate(owner, user.getEmail(), "sender@example.com", "Subject", "Owner");
        verify(templates, never()).findSystemDefault(any());
    }

    @Test
    void brandedCandidateResetUsesRequestedBrandForTemplateAndDelivery() {
        User user = user(1L);
        user.setType(UserType.CANDIDATE.getValue());
        Tenant brand = tenant(30L, "Acme");
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn("acme", Set.of(TenantType.CLIENT, TenantType.OWNER)))
                .thenReturn(Optional.of(brand));
        when(templates.findBrandDefault(30L, EmailTemplateType.PASSWORD_RESET))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{PASSWORD_RESET_CODE}}")));
        when(smtp.sendEmailTemplate(eq(brand), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        service.forgotPassword(new ForgotPasswordReq(user.getEmail()), "acme");

        verify(smtp).sendEmailTemplate(brand, user.getEmail(), "sender@example.com", "Subject",
                "Acme " + user.getPasswordResetCode());
        verify(tenants, never()).findByDeactivatedFalseAndType(TenantType.OWNER);
        verify(templates, never()).findSystemDefault(any());
    }

    @Test
    void forgotPasswordHttpRoutesUseBrandPathOrOwner() throws Exception {
        User branded = user(1L);
        branded.setEmail("branded@example.com");
        branded.setType(UserType.CANDIDATE.getValue());
        User generic = user(1L);
        generic.setEmail("generic@example.com");
        generic.setType(UserType.CANDIDATE.getValue());
        Tenant brand = tenant(30L, "Brand");
        Tenant owner = tenant(20L, "Owner");
        when(users.findByEmailIgnoreCase(branded.getEmail())).thenReturn(Optional.of(branded));
        when(users.findByEmailIgnoreCase(generic.getEmail())).thenReturn(Optional.of(generic));
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn("acme", Set.of(TenantType.CLIENT, TenantType.OWNER)))
                .thenReturn(Optional.of(brand));
        when(tenants.findByDeactivatedFalseAndType(TenantType.OWNER)).thenReturn(Optional.of(owner));
        when(templates.findBrandDefault(anyLong(), eq(EmailTemplateType.PASSWORD_RESET)))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{PASSWORD_RESET_CODE}}")));
        when(smtp.sendEmailTemplate(any(Tenant.class), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        var mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, mock(AuthService.class),
                mock(RegisterTenantUserService.class), mock(RegisterCandidateService.class), mock(TenantService.class))).build();

        mvc.perform(post("/api/auth/forgotPassword/acme").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"branded@example.com\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/forgotPassword").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"generic@example.com\"}")).andExpect(status().isOk());

        verify(smtp).sendEmailTemplate(eq(brand), eq(branded.getEmail()), eq("sender@example.com"),
                eq("Subject"), matches("Brand .{8}"));
        verify(smtp).sendEmailTemplate(eq(owner), eq(generic.getEmail()), eq("sender@example.com"),
                eq("Subject"), matches("Owner .{8}"));
    }

    @Test
    void invalidBrandDoesNotFallBackToOwnerOrSend() {
        User user = user(1L);
        user.setType(UserType.CANDIDATE.getValue());
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        assertThrows(EmailSendException.class, () -> service.forgotPassword(new ForgotPasswordReq(user.getEmail()), "missing"));
        assertNull(user.getPasswordResetCode());
        assertNull(user.getPasswordResetCodeSentDateTime());
        verify(tenants).findByJobBoardPathAndDeactivatedFalseAndTypeIn("missing", Set.of(TenantType.CLIENT, TenantType.OWNER));
        verify(tenants, never()).findByDeactivatedFalseAndType(TenantType.OWNER);
        verifyNoInteractions(templates, smtp);
    }

    @Test
    void staffResetUsesOwnTenantEvenOnAnotherBrandsPage() {
        User user = user(10L);
        Tenant tenant = tenant(10L, "Own Brand");
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(templates.findBrandDefault(10L, EmailTemplateType.PASSWORD_RESET))
                .thenReturn(Optional.of(template("{{BRAND_NAME}}")));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));

        service.forgotPassword(new ForgotPasswordReq(user.getEmail()), "other");

        verify(smtp).sendEmailTemplate(tenant, user.getEmail(), "sender@example.com", "Subject", "Own Brand");
        verify(tenants, never()).findByJobBoardPathAndDeactivatedFalseAndTypeIn(anyString(), anySet());
    }

    @Test
    void forgotPasswordRequestAcceptsEmail() throws Exception {
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var generic = mapper.readValue("{\"email\":\"user@example.com\"}", ForgotPasswordReq.class);
        assertEquals("user@example.com", generic.getEmail());
    }

    @Test
    void missingTemplateOrDeliveryFailureClearsNewCode() {
        User user = user(10L);
        Tenant tenant = tenant(10L, "Brand");
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        assertThrows(EmailSendException.class, () -> service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null));
        assertNull(user.getPasswordResetCode());
        assertNull(user.getPasswordResetCodeSentDateTime());
        verifyNoInteractions(smtp);

        when(templates.findSystemDefault(EmailTemplateType.PASSWORD_RESET)).thenReturn(Optional.of(template("body")));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(false, "delivery"));
        assertThrows(EmailSendException.class, () -> service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null));
        assertNull(user.getPasswordResetCode());
        assertNull(user.getPasswordResetCodeSentDateTime());
    }

    @Test
    void missingOwnerTenantFailsAndClearsCandidateResetCode() {
        User user = user(1L);
        user.setType(UserType.CANDIDATE.getValue());
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        assertThrows(EmailSendException.class, () -> service.forgotPassword(new ForgotPasswordReq(user.getEmail()), null));
        assertNull(user.getPasswordResetCode());
        assertNull(user.getPasswordResetCodeSentDateTime());
        verifyNoInteractions(templates, smtp);
    }

    @Test
    void unknownEmailDoesNotSend() {
        service.forgotPassword(new ForgotPasswordReq("unknown@example.com"), null);
        verifyNoInteractions(tenants, templates, smtp);
        verify(users, never()).save(any());
    }

    private User user(long tenantId) {
        User user = new User();
        user.setId(42L);
        user.setTenantId(tenantId);
        user.setEmail("user@example.com");
        return user;
    }

    private Tenant tenant(long id, String name) {
        Tenant tenant = new Tenant();
        tenant.setId(id);
        tenant.setName(name);
        return tenant;
    }

    private EmailTemplate template(String content) {
        EmailTemplate template = new EmailTemplate();
        template.setSubject("Subject");
        template.setFromEmailAddress("sender@example.com");
        template.setContent(content);
        return template;
    }
}
