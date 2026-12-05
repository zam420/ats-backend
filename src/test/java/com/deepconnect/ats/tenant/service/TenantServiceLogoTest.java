package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantDetailsRes;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType.*;

class TenantServiceLogoTest {
    private final TenantRepository repository = mock(TenantRepository.class);
    private final TenantLogoStorage logos = mock(TenantLogoStorage.class);
    private final TenantSmtpSecret smtpSecret = mock(TenantSmtpSecret.class);
    private final TenantService service = new TenantService(repository, new TenantAccessService(), logos, smtpSecret);
    private final LoggedInUserDetails user = new LoggedInUserDetails(
            1L, 2L, "user-id", "user@example.test", "user name", false, false, List.of());

    @Test
    void logoReadRequiresTenantAccess() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(3L);
        tenant.setJobPostingLogoPath("logo.png");
        when(repository.findByDeactivatedFalseAndPublicIdAndType("tenant", TenantType.CLIENT)).thenReturn(Optional.of(tenant));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(InternalServerException.class, () -> service.findLogoByDeactivatedFalseAndPublicId("tenant"));
            verifyNoInteractions(logos);
            tenant.setOwnerId(2L);
            when(logos.getPath("logo.png")).thenReturn(Path.of("logo.png"));
            assertEquals(Path.of("logo.png"), service.findLogoByDeactivatedFalseAndPublicId("tenant"));
        }
    }

    @Test
    void updateWithoutUploadKeepsExistingLogo() {
        Tenant tenant = new Tenant();
        tenant.setId(5L);
        tenant.setPublicId("tenant");
        tenant.setOwnerId(2L);
        tenant.setJobPostingLogoPath("old-logo.png");
        tenant.setHeaderLogoPath("header.png");
        tenant.setBannerPath("banner.png");
        TenantReq req = new TenantReq();
        req.setId("tenant");
        req.setName("New name");
        req.setJobBoardPath("example");
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals("tenant", service.update(req, null, null, null));
        }

        assertEquals("old-logo.png", tenant.getJobPostingLogoPath());
        assertEquals("header.png", tenant.getHeaderLogoPath());
        assertEquals("banner.png", tenant.getBannerPath());
        assertEquals("example", tenant.getJobBoardPath());
        assertTrue(tenant.isJobBoardEnabled());
        verify(repository).existsByJobBoardPathAndIdNot("example", 5L);
        verifyNoInteractions(logos);
    }

    @Test
    void currentLogoUsesAuthenticatedUsersActiveTenant() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(99L);
        tenant.setJobPostingLogoPath("current-logo.png");
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(tenant));
        when(logos.getPath("current-logo.png")).thenReturn(Path.of("current-logo.png"));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals(Path.of("current-logo.png"), service.findCurrentLogo());
        }
        verify(repository).findByDeactivatedFalseAndId(1L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void currentLogoFailsWhenTenantIsNotActiveOrMissing() {
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.empty());
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(InternalServerException.class, service::findCurrentLogo);
        }
        verifyNoInteractions(logos);
    }

    @Test
    void currentLogoPropagatesMissingLogoFailure() {
        Tenant tenant = new Tenant();
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(tenant));
        when(logos.getPath(null)).thenThrow(new IllegalArgumentException("Tenant has no logo"));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(IllegalArgumentException.class, service::findCurrentLogo);
        }
    }

    @Test
    void detailUsesSnakeCaseLogoFlagWithoutExposingPath() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setJobPostingLogoPath("secret-path.png");
        tenant.setHeaderLogoPath("header-secret.png");
        tenant.setBannerPath("banner-secret.png");
        tenant.setJobBoardPath("example");
        String json = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .writeValueAsString(com.deepconnect.ats.tenant.dto.TenantDetailsRes.from(tenant));
        assertTrue(json.contains("\"has_logo\":true"));
        assertTrue(json.contains("\"has_header_logo\":true"));
        assertTrue(json.contains("\"has_banner\":true"));
        assertTrue(json.contains("\"job_board_path\":\"example\""));
        assertFalse(json.contains("secret-path"));
        assertFalse(json.contains("header-secret"));
        assertFalse(json.contains("banner-secret"));
    }

    @Test
    void updateStoresEachImageSeparatelyAndPreservesPreviousPathsForReplacement() {
        Tenant tenant = new Tenant();
        tenant.setId(5L);
        tenant.setPublicId("tenant");
        tenant.setOwnerId(2L);
        tenant.setJobPostingLogoPath("old-job.png");
        tenant.setHeaderLogoPath("old-header.png");
        tenant.setBannerPath("old-banner.png");
        TenantReq req = new TenantReq();
        req.setId("tenant");
        req.setName("Example");
        req.setJobBoardPath("example");
        MockMultipartFile job = new MockMultipartFile("logo", new byte[] {1});
        MockMultipartFile header = new MockMultipartFile("headerLogo", new byte[] {2});
        MockMultipartFile banner = new MockMultipartFile("banner", new byte[] {3});
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(logos.store(job, "old-job.png", JOB_POSTING)).thenReturn("new-job.png");
        when(logos.store(header, "old-header.png", HEADER)).thenReturn("new-header.png");
        when(logos.store(banner, "old-banner.png", BANNER)).thenReturn("new-banner.png");
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            service.update(req, job, header, banner);
        }
        assertEquals("new-job.png", tenant.getJobPostingLogoPath());
        assertEquals("new-header.png", tenant.getHeaderLogoPath());
        assertEquals("new-banner.png", tenant.getBannerPath());
    }

    @Test
    void createStoresPathAndRejectsDuplicateBeforeSaving() {
        TenantReq req = new TenantReq();
        req.setName("Example");
        req.setJobBoardPath("example");
        MockMultipartFile header = new MockMultipartFile("headerLogo", new byte[] {1});
        MockMultipartFile banner = new MockMultipartFile("banner", new byte[] {2});
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> {
            Tenant tenant = invocation.getArgument(0);
            assertEquals("example", tenant.getJobBoardPath());
            tenant.setPublicId("new-tenant");
            return tenant;
        });
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals("new-tenant", service.create(req, null, header, banner));
            when(repository.existsByJobBoardPath("example")).thenReturn(true);
            assertThrows(CustomException.class, () -> service.create(req));
        }
        verify(repository, times(1)).save(any(Tenant.class));
    }

    @Test
    void updateRejectsDuplicateOnlyAfterAuthorization() {
        Tenant tenant = new Tenant();
        tenant.setId(5L);
        tenant.setOwnerId(2L);
        TenantReq req = new TenantReq();
        req.setId("tenant");
        req.setName("Example");
        req.setJobBoardPath("taken");
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        when(repository.existsByJobBoardPathAndIdNot("taken", 5L)).thenReturn(true);
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(CustomException.class, () -> service.update(req));
            tenant.setOwnerId(3L);
            assertThrows(InternalServerException.class, () -> service.update(req));
        }
        verify(repository, times(1)).existsByJobBoardPathAndIdNot("taken", 5L);
        verify(repository, never()).save(any(Tenant.class));
        verifyNoInteractions(logos);
    }

    @Test
    void newImagesRequireTenantReadAccess() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(3L);
        tenant.setHeaderLogoPath("header.png");
        tenant.setBannerPath("banner.png");
        tenant.setEmailHeaderBannerPath("email-header.png");
        tenant.setEmailFooterBannerPath("email-footer.png");
        when(repository.findByDeactivatedFalseAndPublicIdAndType("tenant", TenantType.CLIENT)).thenReturn(Optional.of(tenant));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(InternalServerException.class, () -> service.findImageByDeactivatedFalseAndPublicId("tenant", HEADER));
            assertThrows(InternalServerException.class, () -> service.findImageByDeactivatedFalseAndPublicId("tenant", BANNER));
            assertThrows(InternalServerException.class, () -> service.findImageByDeactivatedFalseAndPublicId("tenant", EMAIL_HEADER_BANNER));
            assertThrows(InternalServerException.class, () -> service.findImageByDeactivatedFalseAndPublicId("tenant", EMAIL_FOOTER_BANNER));
            tenant.setOwnerId(2L);
            when(logos.getPath("header.png")).thenReturn(Path.of("header.png"));
            when(logos.getPath("banner.png")).thenReturn(Path.of("banner.png"));
            when(logos.getPath("email-header.png")).thenReturn(Path.of("email-header.png"));
            when(logos.getPath("email-footer.png")).thenReturn(Path.of("email-footer.png"));
            assertEquals(Path.of("header.png"), service.findImageByDeactivatedFalseAndPublicId("tenant", HEADER));
            assertEquals(Path.of("banner.png"), service.findImageByDeactivatedFalseAndPublicId("tenant", BANNER));
            assertEquals(Path.of("email-header.png"), service.findImageByDeactivatedFalseAndPublicId("tenant", EMAIL_HEADER_BANNER));
            assertEquals(Path.of("email-footer.png"), service.findImageByDeactivatedFalseAndPublicId("tenant", EMAIL_FOOTER_BANNER));
        }
    }

    @Test
    void brandPathPersistsIndependentlyOfBoardEnabledState() {
        Tenant tenant = new Tenant();
        tenant.setId(5L);
        tenant.setPublicId("tenant");
        tenant.setOwnerId(2L);
        TenantReq req = new TenantReq();
        req.setId("tenant");
        req.setName("Example");
        req.setJobBoardPath("brand");
        req.setJobBoardEnabled(false);
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            service.update(req);
            assertEquals("brand", tenant.getJobBoardPath());
            assertFalse(tenant.isJobBoardEnabled());
            assertFalse(TenantDetailsRes.from(tenant).isJobBoardEnabled());
            req.setJobBoardEnabled(true);
            assertThrows(CustomException.class, () -> service.update(req));
            req.setJobBoardPath(null);
            assertThrows(CustomException.class, () -> service.update(req));
            req.setJobBoardPath("brand");
            tenant.setHeaderLogoPath("header.png");
            tenant.setBannerPath("banner.png");
            service.update(req);
            assertTrue(tenant.isJobBoardEnabled());
            req.setJobBoardEnabled(false);
            req.setJobBoardPath("renamed");
            service.update(req);
            assertEquals("renamed", tenant.getJobBoardPath());
            assertFalse(tenant.isJobBoardEnabled());
            verify(repository).existsByJobBoardPathAndIdNot("renamed", 5L);
        }
    }

    @Test
        void disablingBoardClearsPathAndKeepsExistingImages() {
            Tenant tenant = new Tenant();
            tenant.setId(5L);
            tenant.setPublicId("tenant");
            tenant.setOwnerId(2L);
            tenant.setJobBoardPath("example");
            tenant.setHeaderLogoPath("header.png");
            tenant.setBannerPath("banner.png");
            TenantReq req = new TenantReq();
            req.setId("tenant");
            req.setName("Example");
            when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
            when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                service.update(req);
            }
            assertNull(tenant.getJobBoardPath());
            assertEquals("header.png", tenant.getHeaderLogoPath());
            assertEquals("banner.png", tenant.getBannerPath());
            verify(repository, never()).existsByJobBoardPathAndIdNot(any(), any());
        }

        @Test
        void enabledBoardRequiresHeaderAndBannerBeforeSaving() {
            TenantReq req = new TenantReq();
            req.setName("Example");
            req.setJobBoardPath("example");
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                assertThrows(CustomException.class, () -> service.create(req));
                assertThrows(CustomException.class, () -> service.create(req, null, new MockMultipartFile("headerLogo", new byte[] {1}), null));
            }
            verify(repository, never()).save(any(Tenant.class));
            verifyNoInteractions(logos);
        }

        @Test
        void smtpPasswordIsEncryptedPreservedAndNotReturned() throws Exception {
            Tenant tenant = new Tenant();
            tenant.setId(5L);
            tenant.setPublicId("tenant");
            tenant.setOwnerId(2L);
            TenantReq req = new TenantReq();
            req.setId("tenant");
            req.setName("Example");
            TenantSmtpReq smtp = new TenantSmtpReq();
            smtp.setHost("smtp.example.test");
            smtp.setPort(587);
            smtp.setUsername("account@example.test");
            smtp.setSecurity(SmtpSecurityType.STARTTLS);
            smtp.setPassword("test-password");
            req.setSmtpAccounts(List.of(smtp));
            when(smtpSecret.encrypt("test-password")).thenReturn("encrypted-value");
            when(repository.findForSmtpUpdateByPublicId("tenant")).thenReturn(Optional.of(tenant));
            when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                service.update(req);
                assertEquals("encrypted-value", tenant.getSmtpAccounts().get(0).getPasswordEncrypted());
                tenant.getSmtpAccounts().get(0).setId("account-id");
                smtp.setId("account-id");
                smtp.setPassword("");
                service.update(req);
                assertEquals("encrypted-value", tenant.getSmtpAccounts().get(0).getPasswordEncrypted());
                smtp.setHost("different.example.test");
                assertThrows(CustomException.class, () -> service.update(req));
                smtp.setHost("smtp.example.test");
                smtp.setId("another-tenant-account");
                assertThrows(IllegalArgumentException.class, () -> service.update(req));
                smtp.setId("account-id");
                req.setSmtpAccounts(List.of());
                service.update(req);
                assertTrue(tenant.getSmtpAccounts().isEmpty());
            }
            verify(smtpSecret, times(1)).encrypt(any());
            smtp.setId(null);
            smtp.setPassword("test-password");
            req.setSmtpAccounts(List.of(smtp));
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                service.update(req);
            }
            String details = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                    .writeValueAsString(TenantDetailsRes.fromWithSmtp(tenant));
            assertTrue(details.contains("\"has_password\":true"));
            assertTrue(details.contains("\"username\":\"account@example.test\""));
            assertFalse(details.contains("sender_email"));
            assertFalse(details.contains("encrypted-value"));
            assertFalse(details.contains("test-password"));
            assertNull(TenantDetailsRes.from(tenant).getSmtpAccounts());
        }

        @Test
        void smtpAccountsEnforceMaximumAndUniqueUsernames() {
            TenantReq req = new TenantReq();
            req.setName("Example");
            TenantSmtpReq first = new TenantSmtpReq();
            first.setUsername("account@example.test");
            first.setPassword("password");
            TenantSmtpReq second = new TenantSmtpReq();
            second.setUsername(" ACCOUNT@example.test ");
            second.setPassword("password");
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                req.setSmtpAccounts(List.of(first, second));
                assertThrows(IllegalArgumentException.class, () -> service.create(req));
                req.setSmtpAccounts(List.of(first, first, first, first, first, first));
                assertThrows(IllegalArgumentException.class, () -> service.create(req));
            }
            verify(repository, never()).save(any());
        }

        @Test
        void replacingAndSwappingUsernamesFlushesOldValuesBeforeWritingNewOnes() {
            Tenant tenant = new Tenant();
            tenant.setId(5L);
            tenant.setPublicId("tenant");
            tenant.setOwnerId(2L);
            TenantSmtpAccount first = new TenantSmtpAccount();
            first.setId("first");
            first.setUsername("first@example.test");
            TenantSmtpAccount second = new TenantSmtpAccount();
            second.setId("second");
            second.setUsername("second@example.test");
            TenantSmtpAccount removed = new TenantSmtpAccount();
            removed.setId("removed");
            removed.setUsername("third@example.test");
            tenant.getSmtpAccounts().addAll(List.of(first, second, removed));
            TenantSmtpReq firstEdit = smtpRequest("first", "second@example.test");
            TenantSmtpReq secondEdit = smtpRequest("second", "first@example.test");
            TenantSmtpReq replacement = smtpRequest(null, "third@example.test");
            TenantReq req = new TenantReq();
            req.setId("tenant");
            req.setName("Example");
            req.setSmtpAccounts(List.of(firstEdit, secondEdit, replacement));
            when(repository.findForSmtpUpdateByPublicId("tenant")).thenReturn(Optional.of(tenant));
            when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
            doAnswer(invocation -> {
                assertEquals(2, tenant.getSmtpAccounts().size());
                assertTrue(first.getUsername().startsWith("~smtp-"));
                assertTrue(second.getUsername().startsWith("~smtp-"));
                assertNotEquals(first.getUsername(), second.getUsername());
                return null;
            }).when(repository).flush();
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                service.update(req);
            }
            verify(repository).flush();
            assertEquals("second@example.test", first.getUsername());
            assertEquals("first@example.test", second.getUsername());
            assertTrue(tenant.getSmtpAccounts().stream().anyMatch(a -> "third@example.test".equals(a.getUsername())));
        }

        private TenantSmtpReq smtpRequest(String id, String username) {
            TenantSmtpReq smtp = new TenantSmtpReq();
            smtp.setId(id);
            smtp.setHost("smtp.example.test");
            smtp.setPort(587);
            smtp.setUsername(username);
            smtp.setSecurity(SmtpSecurityType.STARTTLS);
            smtp.setPassword("password");
            return smtp;
        }

        @Test
        void newSmtpConfigurationRequiresPassword() {
            TenantReq req = new TenantReq();
            req.setName("Example");
            TenantSmtpReq smtp = new TenantSmtpReq();
            smtp.setUsername("user@example.test");
            req.setSmtpAccounts(List.of(smtp));
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                assertThrows(CustomException.class, () -> service.create(req));
            }
            verify(repository, never()).save(any(Tenant.class));
            verifyNoInteractions(smtpSecret);
    }
}
