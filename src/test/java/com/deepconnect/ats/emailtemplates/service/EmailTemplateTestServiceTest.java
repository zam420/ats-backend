package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateTestReq;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailTemplateTestServiceTest {
    private final EmailTemplateRepository templates = mock(EmailTemplateRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final TenantSmtpTestService smtp = mock(TenantSmtpTestService.class);
    private final EmailTemplateTestService service = new EmailTemplateTestService(
            templates, new EmailTemplateAccessService(), tenants, smtp);
    private final Tenant tenant = new Tenant();

    private LoggedInUserDetails user(String... permissions) {
        return new LoggedInUserDetails(1L, 2L, "user", "user@example.test", "User", false, false,
                Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList());
    }

    private EmailTemplate template(boolean system, Long tenantId, Long ownerId, EmailTemplateType type) {
        EmailTemplate template = new EmailTemplate();
        template.setIsPublicForAll(system);
        template.setIsPublicForTenant(false);
        template.setTenantId(tenantId);
        template.setOwnerId(ownerId);
        template.setEmailTemplateType(type);
        return template;
    }

    private EmailTemplateTestReq request() {
        var request = new EmailTemplateTestReq();
        request.setFromEmailAddress("sender@example.test");
        request.setSubject("Unsaved subject");
        request.setContent("<p>Unsaved {{BRAND_NAME}}</p>");
        return request;
    }

    @Test
    void ownerCanTestDraftWithoutSaving() {
        when(templates.findByDeactivatedFalseAndPublicId("template"))
                .thenReturn(Optional.of(template(false, 1L, 2L, EmailTemplateType.REJECTION)));
        when(tenants.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(tenant));
        var result = new TenantSmtpTestService.TestResult(true, null);
        when(smtp.testEmailTemplate(tenant, "sender@example.test", "Unsaved subject", "<p>Unsaved {{BRAND_NAME}}</p>"))
                .thenReturn(result);
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user("ete"));
            assertEquals(result, service.test("template", request()));
        }
        verify(smtp).testEmailTemplate(tenant, "sender@example.test", "Unsaved subject", "<p>Unsaved {{BRAND_NAME}}</p>");
        verifyNoMoreInteractions(smtp);
        verify(templates, never()).save(any());
    }

    @Test
    void readOnlyCrossTenantAndRestrictedTemplatesCannotBeTested() {
        var regular = template(false, 1L, 3L, EmailTemplateType.REJECTION);
        regular.setIsPublicForTenant(true);
        when(templates.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(regular));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user("ete"));
            assertThrows(RuntimeException.class, () -> service.test("template", request()));
            regular.setTenantId(9L);
            assertThrows(AccessDeniedException.class, () -> service.test("template", request()));
            regular.setTenantId(1L);
            regular.setOwnerId(2L);
            regular.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
            assertThrows(AccessDeniedException.class, () -> service.test("template", request()));
            auth.when(AuthService::getLoggedInUser).thenReturn(user());
            assertThrows(AccessDeniedException.class, () -> service.test("template", request()));
        }
        verifyNoInteractions(smtp, tenants);
    }

    @Test
    void systemTemplateRequiresSystemAdminAndRestrictedTypeAlsoRequiresTenantAdmin() {
        var system = template(true, 9L, 3L, EmailTemplateType.USER_INVITATION);
        when(templates.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(system));
        when(tenants.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(tenant));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user("ete", "eta"));
            assertThrows(AccessDeniedException.class, () -> service.test("template", request()));
            auth.when(AuthService::getLoggedInUser).thenReturn(user("etsa"));
            assertThrows(AccessDeniedException.class, () -> service.test("template", request()));
            auth.when(AuthService::getLoggedInUser).thenReturn(user("etsa", "eta"));
            service.test("template", request());
        }
        verify(smtp).testEmailTemplate(eq(tenant), anyString(), anyString(), anyString());
    }
}
