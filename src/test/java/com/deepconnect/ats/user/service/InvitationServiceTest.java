package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.deepconnect.ats.auth.dto.AcceptInvitationReq;
import com.deepconnect.ats.auth.dto.InvitationTokenReq;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.RegisterTenantUserService;
import com.deepconnect.ats.auth.service.RefreshTokenService;
import com.deepconnect.ats.common.email.EmailService;
import com.deepconnect.ats.common.email.EmailContent;
import com.deepconnect.ats.common.email.EmailLocalizationService;
import com.deepconnect.ats.common.enums.EmailType;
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
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {
    @Mock UserRepository users;
    @Mock TenantRepository tenants;
    @Mock UserRoleService roles;
    @Mock EmailService mail;
    @Mock EmailLocalizationService emailLocalization;
    @Mock EmailTemplateRepository templates;
    @Mock TenantSmtpTestService tenantSmtp;
    @Mock PasswordEncoderService passwordEncoder;
    @Mock RefreshTokenService refreshTokens;
    @InjectMocks RegisterTenantUserService service;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "frontendBaseUrl", "https://ats.example.test");
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.com", "Admin", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void invitationUsesHashedSingleUseToken() {
        Tenant tenant = new Tenant();
        tenant.setId(10L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(12L);
            user.setPublicId("userpublicid");
            return user;
        });
        when(emailLocalization.getEmailContent(any(), anyMap())).thenAnswer(invocation -> {
            java.util.Map<String, Object> variables = invocation.getArgument(1);
            assertEquals("RemotePeople", variables.get("applicationName"));
            assertEquals(72L, variables.get("validHours"));
            return new EmailContent("Invitation", variables.get("invitationLink").toString());
        });
        service.invite(new InviteUserReq("Jane", "Doe", "Jane@example.com", RoleType.RECRUITER, "other"));
        var userCaptor = ArgumentCaptor.forClass(User.class);
        verify(users, atLeastOnce()).saveAndFlush(userCaptor.capture());
        User user = userCaptor.getValue();
        assertEquals(10L, user.getTenantId());
        assertTrue(user.getDeactivated());
        var body = ArgumentCaptor.forClass(String.class);
        verify(mail).sendEmail(eq("jane@example.com"), anyString(), body.capture());
        var match = Pattern.compile("#([A-Za-z0-9_-]{43})").matcher(body.getValue());
        assertTrue(match.find());
        String token = match.group(1);
        assertNotEquals(token, user.getInvitationTokenHash());
        when(users.findByInvitationTokenHash(anyString())).thenAnswer(invocation ->
                invocation.getArgument(0).equals(user.getInvitationTokenHash()) ? Optional.of(user) : Optional.empty());
        assertEquals("jane@example.com", service.validateInvitation(new InvitationTokenReq(token)));
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        service.resend("userpublicid");
        var bodies = ArgumentCaptor.forClass(String.class);
        verify(mail, times(2)).sendEmail(eq("jane@example.com"), anyString(), bodies.capture());
        var replacement = Pattern.compile("#([A-Za-z0-9_-]{43})").matcher(bodies.getAllValues().get(1));
        assertTrue(replacement.find());
        String replacementToken = replacement.group(1);
        assertNotEquals(token, replacementToken);
        assertThrows(ResponseStatusException.class, () -> service.validateInvitation(new InvitationTokenReq(token)));
        assertEquals("jane@example.com", service.validateInvitation(new InvitationTokenReq(replacementToken)));
        when(passwordEncoder.saltAndHash("password123")).thenReturn("hashed-password");
        service.acceptInvitation(new AcceptInvitationReq(replacementToken, "password123"));
        assertFalse(user.getDeactivated());
        assertNull(user.getInvitationTokenHash());
        assertEquals("hashed-password", user.getPassword());
        verify(refreshTokens).deleteByUserId(12L);
        assertThrows(ResponseStatusException.class, () -> service.acceptInvitation(new AcceptInvitationReq(replacementToken, "password123")));
    }

    @Test
    void expiredAndInactiveInvitationsAreRejected() {
        User user = new User();
        user.setEmail("jane@example.com");
        user.setDeactivated(true);
        user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        when(users.findByInvitationTokenHash(anyString())).thenReturn(Optional.of(user));
        String token = "A".repeat(43);
        assertThrows(ResponseStatusException.class, () -> service.validateInvitation(new InvitationTokenReq(token)));
        user.setInvitationExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(1));
        assertEquals("jane@example.com", service.validateInvitation(new InvitationTokenReq(token)));
        user.setDeactivated(true);
        assertThrows(ResponseStatusException.class, () -> service.validateInvitation(new InvitationTokenReq(token)));
    }

    @Test
    void systemAdminRoleWithoutPermissionCannotAssignSystemRole() {
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_sa"));
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.com", "Admin", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, authorities));
        Tenant tenant = new Tenant();
        tenant.setId(10L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        var error = assertThrows(ResponseStatusException.class,
                () -> service.invite(new InviteUserReq("Jane", "Doe", "jane@example.com", RoleType.SYSTEM_ADMIN, null)));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(roles);
        verifyNoInteractions(mail);
    }

    @Test
    void cannotResendAnotherTenantsInvitation() {
        User user = new User();
        user.setTenantId(20L);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        assertThrows(ResponseStatusException.class, () -> service.resend("userpublicid"));
        verifyNoInteractions(mail);
    }

    @Test
    void systemAdminCanResendForAnotherCompanyWithoutSelectingTenant() {
        var authorities = List.of(new SimpleGrantedAuthority("clnsa"));
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.com", "Admin", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, authorities));
        User user = new User();
        user.setTenantId(20L);
        user.setEmail("jane@example.com");
        user.setDeactivated(true);
        user.setInvitationTokenHash("old-hash");
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setName("Company");
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(20L)).thenReturn(Optional.of(tenant));
        EmailTemplate template = new EmailTemplate();
        template.setSubject("Invitation");
        template.setContent("Link");
        template.setFromEmailAddress("sender@example.com");
        when(templates.findSystemDefault(EmailTemplateType.USER_INVITATION)).thenReturn(Optional.of(template));
        when(tenantSmtp.sendEmailTemplate(tenant, "jane@example.com", "sender@example.com", "Invitation", "Link"))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        service.resend("userpublicid");
        verify(tenantSmtp).sendEmailTemplate(tenant, "jane@example.com", "sender@example.com", "Invitation", "Link");
        assertNotEquals("old-hash", user.getInvitationTokenHash());
    }

    @Test
    void resendRejectsPublicTenantEvenForSystemAdmin() {
        var authorities = List.of(new SimpleGrantedAuthority("clnsa"));
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.com", "Admin", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, authorities));
        User user = new User();
        user.setTenantId(20L);
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.PUBLIC);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(20L)).thenReturn(Optional.of(tenant));
        assertThrows(ResponseStatusException.class, () -> service.resend("userpublicid"));
        verifyNoInteractions(mail);
    }

    @Test
    void duplicateEmailIsRejectedWithoutSending() {
        Tenant tenant = new Tenant();
        tenant.setId(10L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(users.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);
        assertThrows(ResponseStatusException.class,
                () -> service.invite(new InviteUserReq("Jane", "Doe", "Jane@example.com", RoleType.RECRUITER, null)));
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(mail);
    }

    @Test
    void systemAdminUsesSelectedTenantAndMayAssignSystemRole() {
        var authorities = List.of(new SimpleGrantedAuthority("clnsa"));
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.com", "Admin", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, authorities));
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndPublicId("company")).thenReturn(Optional.of(tenant));
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(12L);
            user.setPublicId("userpublicid");
            return user;
        });
        when(emailLocalization.getEmailContent(any(), anyMap())).thenReturn(new EmailContent("Invitation", "Link"));
        service.invite(new InviteUserReq("Jane", "Doe", "jane@example.com", RoleType.SYSTEM_ADMIN, "company"));
        var user = ArgumentCaptor.forClass(User.class);
        verify(users, atLeastOnce()).saveAndFlush(user.capture());
        assertEquals(20L, user.getValue().getTenantId());
        verify(roles).addUserToRole(com.deepconnect.ats.rbac.enums.RoleType.SYSTEM_ADMIN, 12L, "userpublicid");
    }

    @Test
    void localizedTemplatesRenderSuppliedValuesSafely() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("localization/email/templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        for (String locale : List.of("en_US", "zh_CN")) {
            String html = engine.process("account_invitation_" + locale, new Context(Locale.ROOT,
                    Map.of("applicationName", "Example <App>", "validHours", 36, "invitationLink", "https://example.test/#token")));
            assertTrue(html.contains("Example &lt;App&gt;"));
            assertTrue(html.contains("36"));
            assertTrue(html.contains("https://example.test/#token"));
            assertFalse(html.contains("RemotePeople"));
        }
    }

    @Test
    void invitationSubjectsResolveFromLocalizedEmailBundles() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("localization/email/email");
        messages.setDefaultEncoding("UTF-8");
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("localization/email/templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var service = new EmailLocalizationService(messages, engine);
        for (Locale locale : List.of(Locale.US, Locale.SIMPLIFIED_CHINESE)) {
            var request = new MockHttpServletRequest();
            request.addPreferredLocale(locale);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            var content = service.getEmailContent(EmailType.ACCOUNT_INVITATION,
                    Map.of("applicationName", "Example", "validHours", 72, "invitationLink", "https://example.test/#token"));
            assertFalse(content.getSubject().isBlank());
            assertTrue(content.getBody().contains("Example"));
        }
    }

    @Test
    void invitationRequestsDeserializeJsonObjects() throws Exception {
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var validation = mapper.readValue("{\"token\":\"example-token\"}", InvitationTokenReq.class);
        assertEquals("example-token", validation.getToken());
        var acceptance = mapper.readValue("{\"token\":\"example-token\",\"password\":\"password123\"}", AcceptInvitationReq.class);
        assertEquals("example-token", acceptance.getToken());
        assertEquals("password123", acceptance.getPassword());
    }

    @Test
    void invitationRoleCannotBeAnArray() {
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        assertThrows(com.fasterxml.jackson.databind.JsonMappingException.class, () -> mapper.readValue(
                "{\"first_name\":\"Jane\",\"last_name\":\"Doe\",\"email\":\"jane@example.com\",\"role\":[\"rec\",\"itv\"]}",
                InviteUserReq.class));
    }
}
