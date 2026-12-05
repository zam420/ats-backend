package com.deepconnect.ats.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.jsoup.Jsoup;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.AfterEach;

import com.deepconnect.ats.auth.dto.InvitationTokenReq;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.EmailSendException;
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
import com.deepconnect.ats.user.service.UserServiceV2;

@ExtendWith(MockitoExtension.class)
class InvitationTemplateTest {
    @Mock UserRepository users;
    @Mock TenantRepository tenants;
    @Mock UserRoleService roles;
    @Mock EmailTemplateRepository templates;
    @Mock TenantSmtpTestService smtp;
    @Mock PasswordEncoderService passwords;
    @Mock RefreshTokenService refreshTokens;
    @Mock UserServiceV2 userService;
    @InjectMocks RegisterTenantUserService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "frontendBaseUrl", "https://ats.example.test/base/");
        ReflectionTestUtils.setField(service, "invitationValidHours", 72L);
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.test", "Admin", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Tenant tenant(long id, String path) {
        Tenant tenant = new Tenant();
        tenant.setId(id);
        tenant.setName("Acme & Co");
        tenant.setJobBoardPath(path);
        tenant.setType(TenantType.CLIENT);
        return tenant;
    }

    private User user() {
        User user = new User();
        user.setId(12L);
        user.setPublicId("invited");
        user.setEmail("jane@example.test");
        user.setFirstName("Jane");
        user.setLastName("Doe");
        user.setDeactivated(true);
        return user;
    }

    private EmailTemplate template(String body) {
        EmailTemplate template = new EmailTemplate();
        template.setFromEmailAddress("sender@example.test");
        template.setSubject("Invitation subject");
        template.setContent(body);
        return template;
    }

    private void stubInvite(User user) {
        when(userService.getBasicUserObjectForCreation(anyString(), anyString(), anyString())).thenReturn(user);
        when(userService.getAccessibleRoles()).thenReturn(List.of(RoleType.RECRUITER));
    }

    @Test
    void brandTemplateIsUsedForInviteAndResendWithSingleUseTokens() {
        Tenant tenant = tenant(10L, "riot");
        User user = user();
        stubInvite(user);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        String content = "<p>{{USER_NAME}} {{USER_NAME}} {{BRAND_NAME}} {{BRAND_NAME}} "
                + "{{USER_INVITATION_VALIDATION_PERIOD}} {{USER_INVITATION_VALIDATION_PERIOD}}</p>"
                + "<a href=\"{{INVITATION_LINK}}\">{{INVITATION_LINK}}</a>";
        when(templates.findBrandDefault(10L, EmailTemplateType.USER_INVITATION)).thenReturn(Optional.of(template(content)));
        when(smtp.sendEmailTemplate(eq(tenant), eq(user.getEmail()), eq("sender@example.test"),
                eq("Invitation subject"), anyString())).thenReturn(new TenantSmtpTestService.TestResult(true, null));
        service.invite(new InviteUserReq("Jane", "Doe", user.getEmail(), RoleType.RECRUITER, null));

        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(smtp).sendEmailTemplate(eq(tenant), eq(user.getEmail()), eq("sender@example.test"),
                eq("Invitation subject"), bodies.capture());
        String body = bodies.getValue();
        var matcher = Pattern.compile("https://ats\\.example\\.test/base/riot/accept-invitation#([A-Za-z0-9_-]{43})").matcher(body);
        assertTrue(matcher.find());
        String token = matcher.group(1);
        assertTrue(matcher.find());
        assertEquals(token, matcher.group(1));
        assertTrue(body.contains("Jane Doe Jane Doe Acme &amp; Co Acme &amp; Co 72 hours 72 hours"));
        assertNotEquals(token, user.getInvitationTokenHash());
        verify(templates, never()).findSystemDefault(any());
        when(users.findByInvitationTokenHash(anyString())).thenAnswer(call ->
                call.getArgument(0).equals(user.getInvitationTokenHash()) ? Optional.of(user) : Optional.empty());
        assertEquals(user.getEmail(), service.validateInvitation(new InvitationTokenReq(token)));
        when(users.findByPublicIdForUpdate("invited")).thenReturn(Optional.of(user));
        service.resend("invited");
        verify(smtp, times(2)).sendEmailTemplate(eq(tenant), eq(user.getEmail()), eq("sender@example.test"),
                eq("Invitation subject"), bodies.capture());
        var newLink = Pattern.compile("#([A-Za-z0-9_-]{43})").matcher(bodies.getAllValues().get(2));
        assertTrue(newLink.find());
        assertNotEquals(token, newLink.group(1));
        assertEquals(user.getEmail(), service.validateInvitation(new InvitationTokenReq(newLink.group(1))));
    }

    @Test
    void systemDefaultUsesInvitedTenantForCrossTenantInvite() {
        var authorities = List.of(new SimpleGrantedAuthority("clnsa"));
        var caller = new LoggedInUserDetails(10L, 1L, "admin", "admin@example.test", "Admin", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, authorities));
        Tenant tenant = tenant(20L, null);
        User user = user();
        stubInvite(user);
        when(tenants.findByDeactivatedFalseAndPublicId("company")).thenReturn(Optional.of(tenant));
        when(tenants.findByDeactivatedFalseAndId(20L)).thenReturn(Optional.of(tenant));
        when(templates.findSystemDefault(EmailTemplateType.USER_INVITATION))
                .thenReturn(Optional.of(template("{{BRAND_NAME}} {{INVITATION_LINK}}")));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        service.invite(new InviteUserReq("Jane", "Doe", user.getEmail(), RoleType.RECRUITER, "company"));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(templates).findBrandDefault(20L, EmailTemplateType.USER_INVITATION);
        verify(smtp).sendEmailTemplate(eq(tenant), eq(user.getEmail()), eq("sender@example.test"),
                eq("Invitation subject"), body.capture());
        var link = Jsoup.parseBodyFragment(body.getValue()).selectFirst("a[href]");
        assertNotNull(link);
        assertTrue(link.attr("href").matches("https://ats\\.example\\.test/base/accept-invitation#[A-Za-z0-9_-]{43}"));
        assertEquals(link.attr("href"), link.text());
        assertTrue(body.getValue().startsWith("Acme &amp; Co "));
    }

    @Test
    void invitationLinksInTextAreClickableWithoutChangingExistingLinksOrAttributes() {
        Tenant tenant = tenant(10L, "riot");
        User user = user();
        stubInvite(user);
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        String content = "<p title=\"{{INVITATION_LINK}}\">First {{INVITATION_LINK}} &amp; "
                + "<b>{{INVITATION_LINK}}</b></p>"
                + "<a class=\"button\" href=\"{{INVITATION_LINK}}\"><strong>{{INVITATION_LINK}}</strong></a>";
        when(templates.findBrandDefault(10L, EmailTemplateType.USER_INVITATION))
                .thenReturn(Optional.of(template(content)));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        service.invite(new InviteUserReq("Jane", "Doe", user.getEmail(), RoleType.RECRUITER, null));
        var body = ArgumentCaptor.forClass(String.class);
        verify(smtp).sendEmailTemplate(eq(tenant), eq(user.getEmail()), anyString(), anyString(), body.capture());
        var document = Jsoup.parseBodyFragment(body.getValue());
        var links = document.select("a");
        assertEquals(3, links.size());
        String url = links.get(0).attr("href");
        assertTrue(url.matches("https://ats\\.example\\.test/base/riot/accept-invitation#[A-Za-z0-9_-]{43}"));
        for (var link : links) {
            assertEquals(url, link.attr("href"));
            assertEquals(url, link.text());
        }
        assertEquals(url, document.selectFirst("p").attr("title"));
        assertTrue(body.getValue().contains(" &amp; <b>"));
        assertTrue(body.getValue().contains("<a class=\"button\" href=\"" + url + "\"><strong>" + url + "</strong></a>"));
    }

    @Test
    void missingTemplateOrDeliveryFailureDoesNotReplaceResendToken() {
        Tenant tenant = tenant(10L, "riot");
        User user = user();
        user.setTenantId(10L);
        user.setInvitationTokenHash("old-hash");
        when(users.findByPublicIdForUpdate("invited")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        assertThrows(EmailSendException.class, () -> service.resend("invited"));
        verifyNoInteractions(smtp);
        assertEquals("old-hash", user.getInvitationTokenHash());
        when(templates.findSystemDefault(EmailTemplateType.USER_INVITATION))
                .thenReturn(Optional.of(template("{{INVITATION_LINK}}")));
        when(smtp.sendEmailTemplate(eq(tenant), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new TenantSmtpTestService.TestResult(false, "delivery"));
        assertThrows(EmailSendException.class, () -> service.resend("invited"));
        assertEquals("old-hash", user.getInvitationTokenHash());
        verify(users, never()).saveAndFlush(any());
    }
}
