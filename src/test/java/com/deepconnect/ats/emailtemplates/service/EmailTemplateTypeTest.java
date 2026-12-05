package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateDetailsRes;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateReq;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplatePlaceholderType;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateShareRepository;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailTemplateTypeTest {
    private final EmailTemplateRepository repository = mock(EmailTemplateRepository.class);
    private final EmailTemplateAccessService access = mock(EmailTemplateAccessService.class);
    private final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
    private final EmailTemplateService service;
    private final LoggedInUserDetails user = new LoggedInUserDetails(
            1L, 2L, "user", "user@example.test", "User", false, false, List.of());
    private final LoggedInUserDetails admin = new LoggedInUserDetails(
            1L, 2L, "user", "user@example.test", "User", false, false,
            List.of(new SimpleGrantedAuthority("eta")));

    EmailTemplateTypeTest() {
        messages.setBasename("localization/enums/enums");
        messages.setDefaultEncoding("UTF-8");
        service = new EmailTemplateService(new EnumsResService(new LocalizationService(messages)),
                mock(UserServiceV2.class), access, repository,
                mock(EmailTemplateShareRepository.class), mock(TenantRepository.class));
        ReflectionTestUtils.setField(service, "systemDefaultEmail", "system@example.test");
        when(repository.lockTemplateDefaults()).thenReturn(Optional.of(1));
    }

    @Test
    void systemAdminCanReadSystemTemplateButNotAnUnsharedTenantTemplate() {
        var systemAdmin = new LoggedInUserDetails(
                1L, 2L, "user", "user@example.test", "User", false, false,
                List.of(new SimpleGrantedAuthority("etsa")));
        var accessService = new EmailTemplateAccessService();
        var systemTemplate = mock(EmailTemplate.class);
        when(systemTemplate.getIsPublicForAll()).thenReturn(true);
        assertDoesNotThrow(() -> accessService.assertReadAccess(systemAdmin, systemTemplate));

        var tenantTemplate = mock(EmailTemplate.class);
        assertThrows(InternalServerException.class,
                () -> accessService.assertReadAccess(systemAdmin, tenantTemplate));
    }

    @Test
    void filtersIncludeLocalizedTypesAndExactPlaceholderCodes() throws Exception {
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInTenantId).thenReturn(null);
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            var filters = service.getFilters();
            assertEquals(List.of("APPLICATION_ACKNOWLEDGEMTN", "REJECTION",
                    "ONLINE_EVALUATION_INVITE", "ONSITE_EVALUATION_INVITE"),
                    filters.getEmailTemplateTypes().stream().map(t -> t.getCode()).toList());
            assertEquals("Application Acknowledgement", filters.getEmailTemplateTypes().get(0).getName());
            assertEquals(List.of(EmailTemplatePlaceholderType.values()).stream().map(Enum::name).toList(),
                    filters.getEmailTemplatePlaceholderTypes().stream().map(t -> t.getCode()).toList());
            ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
            var json = mapper.valueToTree(filters);
            assertEquals("ONLINE_EVALUATION_INVITE", json.get("email_template_types").get(2).get("code").asText());
            assertEquals("ONSITE_EVALUATION_LOCATION", json.get("email_template_placeholder_types").get(7).get("code").asText());
            assertEquals("Onsite Evaluation Location", json.get("email_template_placeholder_types").get(7).get("name").asText());
        }
    }

    @Test
    void filtersLocalizePlaceholderNamesWithoutChangingCodes() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPreferredLocale(Locale.FRANCE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInTenantId).thenReturn(null);
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            var candidate = service.getFilters().getEmailTemplatePlaceholderTypes().get(0);
            assertEquals("CANDIDATE_NAME", candidate.getCode());
            assertEquals("Nom du candidat", candidate.getName());
            assertEquals("Nom du candidat", candidate.getDescription());
            var invitationPeriods = Map.of(
                    "en-US", "User Invitation Validation Period",
                    "de-DE", "Gültigkeitsdauer der Benutzereinladung",
                    "es-ES", "Periodo de validez de la invitación de usuario",
                    "fr-FR", "Durée de validité de l’invitation utilisateur",
                    "pt-PT", "Período de validade do convite de utilizador",
                    "zh-CN", "用户邀请有效期");
            for (var entry : Map.of(
                    "en-US", "User Name", "de-DE", "Name des Benutzers",
                    "es-ES", "Nombre del usuario", "fr-FR", "Nom de l’utilisateur",
                    "pt-PT", "Nome do utilizador", "zh-CN", "用户姓名").entrySet()) {
                MockHttpServletRequest localized = new MockHttpServletRequest();
                localized.addPreferredLocale(Locale.forLanguageTag(entry.getKey()));
                RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(localized));
                var placeholders = service.getFilters().getEmailTemplatePlaceholderTypes();
                var userName = placeholders.stream()
                        .filter(p -> p.getCode().equals("USER_NAME")).findFirst().orElseThrow();
                assertEquals(entry.getValue(), userName.getName());
                assertEquals(entry.getValue(), userName.getDescription());
                var period = placeholders.stream()
                        .filter(p -> p.getCode().equals("USER_INVITATION_VALIDATION_PERIOD")).findFirst().orElseThrow();
                assertEquals(invitationPeriods.get(entry.getKey()), period.getName());
                assertEquals(invitationPeriods.get(entry.getKey()), period.getDescription());
            }
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void listResponsesLocalizeEveryVisibleTypeIncludingRestrictedTypes() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPreferredLocale(Locale.FRANCE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        var restricted = new EmailTemplate();
        restricted.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
        restricted.setIsDefaultSystemTemplate(true);
        var page = new PageImpl<>(List.of(restricted, new EmailTemplate()));
        when(repository.findByDeactivatedFalseAndIsPublicForAllTrue(any(), any())).thenReturn(page);
        when(repository.findByDeactivatedFalseAndTenantIdAndOwnerId(any(), any(), any(), any())).thenReturn(page);
        when(repository.findPublicOrSharedForTenant(any(), any(), any(), any())).thenReturn(page);
        when(repository.findAllForTenantAdmin(any(), any())).thenReturn(page);
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            auth.when(AuthService::getLoggedInTenantId).thenReturn(admin.getTenantId());
            when(access.isUserInInterviewPlanAdminRole(admin)).thenReturn(true);
            var query = new AtsPageQuery();
            var responses = List.of(service.findAllSystemTemplates(query), service.findAllForPlanOwner(query),
                    service.findAllSharedWithUser(query), service.findAll(query));
            ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
            for (var response : responses) {
                var json = mapper.valueToTree(response).get("data_list");
                assertEquals("USER_INVITATION", json.get(0).get("email_template_type").asText());
                assertEquals("Invitation d’utilisateur", json.get(0).get("email_template_type_name").asText());
                assertTrue(json.get(0).get("is_default_system_template").asBoolean());
                assertTrue(json.get(1).get("email_template_type_name").isNull());
            }
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void restrictedTypesAreOnlyAvailableToEmailTemplateAdmins() {
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInTenantId).thenReturn(null);
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            assertEquals(List.of("APPLICATION_ACKNOWLEDGEMTN", "REJECTION", "ONLINE_EVALUATION_INVITE",
                            "ONSITE_EVALUATION_INVITE", "USER_INVITATION", "PASSWORD_RESET", "CANDIDATE_ACCOUNT_ACTIVATION"),
                    service.getFilters().getEmailTemplateTypes().stream().map(t -> t.getCode()).toList());
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            for (var type : List.of(EmailTemplateType.USER_INVITATION, EmailTemplateType.PASSWORD_RESET,
                    EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION)) {
                EmailTemplateReq request = request(type, "<p>{{INVITATION_LINK}}</p>");
                assertThrows(InternalServerException.class, () -> service.create(request));
            }
            verify(repository, never()).save(any());
        }
    }

    @Test
    void restrictedTypesRequireEveryApplicablePlaceholderOnCreateAndUpdate() {
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            for (var type : List.of(EmailTemplateType.USER_INVITATION, EmailTemplateType.PASSWORD_RESET,
                    EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION)) {
                assertThrows(CustomException.class, () -> service.create(request(type, "<p>No placeholders</p>")));
            }
            assertThrows(CustomException.class, () -> service.create(request(EmailTemplateType.PASSWORD_RESET,
                    "<p>{{PASSWORD_RESET_CODE}}</p>")));
            service.create(request(EmailTemplateType.USER_INVITATION, "<p>{{INVITATION_LINK}}</p>"));
            service.create(request(EmailTemplateType.PASSWORD_RESET,
                    "<p>{{PASSWORD_RESET_CODE}} {{PASSWORD_RESET_VALIDATION_PERIOD}}</p>"));
            service.create(request(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION,
                    "<p>{{ACCOUNT_ACTIVATION_CODE}}</p>"));

            EmailTemplate existing = new EmailTemplate();
            existing.setId(5L);
            existing.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(existing));
            EmailTemplateReq update = request(EmailTemplateType.PASSWORD_RESET, "<p>{{PASSWORD_RESET_CODE}}</p>");
            update.setId("template");
            assertThrows(CustomException.class, () -> service.update(update));
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            update.setEmailTemplateType(null);
            assertThrows(InternalServerException.class, () -> service.update(update));
        }
    }

    @Test
    void validationRequiresCodesInVisibleTextRegardlessOfLocale() {
        MockHttpServletRequest http = new MockHttpServletRequest();
        http.addPreferredLocale(Locale.FRANCE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(http));
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            service.create(request(EmailTemplateType.PASSWORD_RESET,
                    "<p>{{PASSWORD_RESET_<b>CODE</b>}} {{PASSWORD_RESET_VALIDATION_PERIOD}}</p>"));
            assertThrows(CustomException.class, () -> service.create(request(EmailTemplateType.PASSWORD_RESET,
                    "<p>{{Password Reset Code}} {{Durée de validité du code de réinitialisation}}</p>")));
            assertThrows(CustomException.class, () -> service.create(request(EmailTemplateType.USER_INVITATION,
                    "<a href='{{INVITATION_LINK}}'>Click here</a>")));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void detailReturnsStoredContentUnchanged() {
        String content = "<p>{{PASSWORD_RESET_CODE}}</p>";
        EmailTemplate entity = new EmailTemplate();
        entity.setContent(content);
        when(repository.findByPublicIdAndDeactivatedFalse("template")).thenReturn(Optional.of(entity));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            assertEquals(content, service.findByPublicIdForTenant("template").getContent());
        }
    }

    private EmailTemplateReq request(EmailTemplateType type, String content) {
        EmailTemplateReq request = new EmailTemplateReq();
        request.setName("Example");
        request.setSubject("Subject");
        request.setFromEmailAddress("system@example.test");
        request.setEmailTemplateType(type);
        request.setContent(content);
        return request;
    }

    @Test
    void createAndUpdatePreserveTypeInDetails() throws Exception {
        ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        EmailTemplateReq request = mapper.readValue("""
                {"name":"Example","subject":"Subject","content":"Body",
                 "from_email_address":"system@example.test","email_template_type":"ONLINE_EVALUATION_INVITE"}
                """, EmailTemplateReq.class);
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            service.create(request);
            var saved = org.mockito.ArgumentCaptor.forClass(EmailTemplate.class);
            verify(repository).save(saved.capture());
            EmailTemplate entity = saved.getValue();
            assertEquals(EmailTemplateType.ONLINE_EVALUATION_INVITE, entity.getEmailTemplateType());
            assertEquals("ONLINE_EVALUATION_INVITE",
                    mapper.valueToTree(EmailTemplateDetailsRes.from(entity)).get("email_template_type").asText());

            entity.setId(5L);
            when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(entity));
            request.setId("template");
            request.setEmailTemplateType(EmailTemplateType.REJECTION);
            service.update(request);
            assertEquals(EmailTemplateType.REJECTION, entity.getEmailTemplateType());
        }
    }

    @Test
    void templateTypeIsRequiredForRequestsAndEntities() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = request(null, "Body");
            assertTrue(validator.validateProperty(request, "emailTemplateType").stream()
                    .anyMatch(v -> v.getMessageTemplate().contains("field.emailTemplate.templateType")));
            assertEquals(1, validator.validateProperty(new EmailTemplate(), "emailTemplateType").size());
        }
    }

    @Test
    void firstSystemTemplateIsDefaultAndOrdinaryTemplatesCannotBecomeDefault() {
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var request = request(EmailTemplateType.REJECTION, "Body");
            service.createSystemTemplate(request);
            var saved = org.mockito.ArgumentCaptor.forClass(EmailTemplate.class);
            verify(repository).save(saved.capture());
            assertEquals(true, saved.getValue().getIsDefaultSystemTemplate());
            assertEquals(true, EmailTemplateDetailsRes.from(saved.getValue()).getIsDefaultSystemTemplate());
            ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
            assertEquals(true, mapper.valueToTree(EmailTemplateDetailsRes.from(saved.getValue()))
                    .get("is_default_system_template").asBoolean());
            request.setIsDefaultSystemTemplate(true);
            service.create(request);
            verify(repository, times(2)).save(saved.capture());
            assertEquals(false, saved.getValue().getIsDefaultSystemTemplate());
        }
    }

    @Test
    void explicitlySelectingAnotherDefaultClearsThePreviousOne() {
        var oldDefault = new EmailTemplate();
        oldDefault.setId(5L);
        oldDefault.setIsDefaultSystemTemplate(true);
        when(repository.findSystemDefaultForUpdate(EmailTemplateType.REJECTION)).thenReturn(Optional.of(oldDefault));
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var request = request(EmailTemplateType.REJECTION, "Body");
            service.createSystemTemplate(request);
            var saved = org.mockito.ArgumentCaptor.forClass(EmailTemplate.class);
            verify(repository).save(saved.capture());
            assertEquals(false, saved.getValue().getIsDefaultSystemTemplate());
            request.setIsDefaultSystemTemplate(true);
            service.createSystemTemplate(request);
            verify(repository).saveAndFlush(oldDefault);
            assertEquals(false, oldDefault.getIsDefaultSystemTemplate());
            verify(repository, times(2)).save(saved.capture());
            assertEquals(true, saved.getValue().getIsDefaultSystemTemplate());
        }
    }

    @Test
    void editingAnExistingDefaultKeepsItDefaultWhenUnchecked() {
        var current = new EmailTemplate();
        current.setId(5L);
        current.setIsPublicForAll(true);
        current.setEmailTemplateType(EmailTemplateType.REJECTION);
        current.setIsDefaultSystemTemplate(true);
        when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(current));
        when(repository.findSystemDefaultForUpdate(EmailTemplateType.REJECTION)).thenReturn(Optional.of(current));
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var request = request(EmailTemplateType.REJECTION, "Body");
            request.setId("template");
            request.setIsDefaultSystemTemplate(false);
            service.updateSystemTemplate(request);
            assertEquals(true, current.getIsDefaultSystemTemplate());
            verify(repository, never()).saveAndFlush(any());
        }
    }

    @Test
    void changingTheTypeOfADefaultReplacesTheSelectedTypesDefault() {
        var current = new EmailTemplate();
        current.setId(5L);
        current.setIsPublicForAll(true);
        current.setEmailTemplateType(EmailTemplateType.REJECTION);
        current.setIsDefaultSystemTemplate(true);
        var other = new EmailTemplate();
        other.setId(6L);
        other.setIsDefaultSystemTemplate(true);
        when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(current));
        when(repository.findSystemDefaultForUpdate(EmailTemplateType.ONLINE_EVALUATION_INVITE))
                .thenReturn(Optional.of(other));
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var request = request(EmailTemplateType.ONLINE_EVALUATION_INVITE, "Body");
            request.setId("template");
            request.setIsDefaultSystemTemplate(true);
            service.updateSystemTemplate(request);
            assertEquals(false, other.getIsDefaultSystemTemplate());
            assertEquals(true, current.getIsDefaultSystemTemplate());
            assertEquals(EmailTemplateType.ONLINE_EVALUATION_INVITE, current.getEmailTemplateType());
        }
    }

    @Test
    void brandDefaultCanBeReplacedTransferredAndUnset() {
        var current = new EmailTemplate();
        current.setId(5L);
        current.setTenantId(1L);
        current.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
        var old = new EmailTemplate();
        old.setId(6L);
        old.setIsDefaultBrandTemplate(true);
        when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(current));
        when(repository.findBrandDefaultForUpdate(1L, EmailTemplateType.USER_INVITATION)).thenReturn(Optional.of(old));
        when(repository.save(any(EmailTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var req = request(EmailTemplateType.USER_INVITATION, "<p>{{INVITATION_LINK}}</p>");
            req.setId("template");
            req.setIsDefaultBrandTemplate(true);
            service.update(req);
            assertEquals(false, old.getIsDefaultBrandTemplate());
            assertEquals(true, current.getIsDefaultBrandTemplate());
            verify(repository).saveAndFlush(old);
            var json = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                    .valueToTree(EmailTemplateDetailsRes.from(current));
            assertTrue(json.get("is_default_brand_template").asBoolean());

            var other = new EmailTemplate();
            other.setId(7L);
            other.setIsDefaultBrandTemplate(true);
            when(repository.findBrandDefaultForUpdate(1L, EmailTemplateType.PASSWORD_RESET)).thenReturn(Optional.of(other));
            req.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            req.setContent("<p>{{PASSWORD_RESET_CODE}} {{PASSWORD_RESET_VALIDATION_PERIOD}}</p>");
            req.setIsDefaultBrandTemplate(null);
            service.update(req);
            assertEquals(false, other.getIsDefaultBrandTemplate());
            assertEquals(true, current.getIsDefaultBrandTemplate());
            assertEquals(EmailTemplateType.PASSWORD_RESET, current.getEmailTemplateType());

            req.setIsDefaultBrandTemplate(false);
            service.update(req);
            assertEquals(false, current.getIsDefaultBrandTemplate());
            current.setIsDefaultBrandTemplate(true);
            req.setIsDefaultBrandTemplate(null);
            req.setEmailTemplateType(EmailTemplateType.REJECTION);
            req.setContent("Body");
            service.update(req);
            assertEquals(false, current.getIsDefaultBrandTemplate());
        }
    }

    @Test
    void brandDefaultIsNotAllowedOnCreateSystemOrWithoutAdminPermission() {
        var current = new EmailTemplate();
        current.setId(5L);
        current.setTenantId(1L);
        current.setEmailTemplateType(EmailTemplateType.REJECTION);
        when(repository.findByDeactivatedFalseAndPublicId("template")).thenReturn(Optional.of(current));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            var req = request(EmailTemplateType.USER_INVITATION, "<p>{{INVITATION_LINK}}</p>");
            req.setIsDefaultBrandTemplate(true);
            assertThrows(InternalServerException.class, () -> service.create(req));
            assertThrows(InternalServerException.class, () -> service.createSystemTemplate(req));
            req.setId("template");
            req.setEmailTemplateType(EmailTemplateType.REJECTION);
            req.setContent("Body");
            assertThrows(InternalServerException.class, () -> service.update(req));
            req.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
            req.setContent("<p>{{INVITATION_LINK}}</p>");
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(InternalServerException.class, () -> service.update(req));
            verify(repository, never()).save(any());
        }
    }
}
