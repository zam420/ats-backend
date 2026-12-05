package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CurrentBrandServiceTest {
    private final TenantRepository repository = mock(TenantRepository.class);
    private final TenantLogoStorage logos = mock(TenantLogoStorage.class);
    private final TenantService service = new TenantService(repository, new TenantAccessService(), logos, mock(TenantSmtpSecret.class));
    private final LoggedInUserDetails user = new LoggedInUserDetails(
            1L, 2L, "user-id", "user@example.test", "user", false, false,
            List.of(new SimpleGrantedAuthority("clncure")));

    @Test
    void currentBrandSavesPathWithoutEnablingBoard() {
        Tenant own = new Tenant();
        own.setId(1L);
        own.setPublicId("own");
        own.setOwnerId(2L);
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TenantReq req = new TenantReq();
        req.setId("own");
        req.setName("Example");
        req.setJobBoardPath("brand");
        req.setJobBoardEnabled(false);
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            service.updateCurrentBrand(req, null, null, null, null, null);
            assertEquals("brand", service.findCurrentBrand().getJobBoardPath());
            assertFalse(service.findCurrentBrand().isJobBoardEnabled());
            assertNull(service.findCurrentJobBoardPath());
        }
    }

    @Test
    void emailBannersAreIndependentAndRetainedWhenDisabled() {
        Tenant own = new Tenant();
        own.setId(1L);
        own.setPublicId("own");
        own.setOwnerId(2L);
        assertFalse(own.isEmailHeaderBannerEnabled());
        assertFalse(own.isEmailFooterBannerEnabled());
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(repository.findByDeactivatedFalseAndPublicId("own")).thenReturn(Optional.of(own));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var header = new org.springframework.mock.web.MockMultipartFile("emailHeaderBanner", "header.png", "image/png", new byte[] {1});
        var footer = new org.springframework.mock.web.MockMultipartFile("emailFooterBanner", "footer.png", "image/png", new byte[] {2});
        var replacement = new org.springframework.mock.web.MockMultipartFile("emailFooterBanner", "replacement.png", "image/png", new byte[] {3});
        when(logos.store(eq(header), isNull(), eq(EMAIL_HEADER_BANNER))).thenReturn("header.png");
        when(logos.store(eq(footer), isNull(), eq(EMAIL_FOOTER_BANNER))).thenReturn("footer.png");
        when(logos.store(eq(replacement), eq("footer.png"), eq(EMAIL_FOOTER_BANNER))).thenReturn("replacement.png");
        TenantReq req = new TenantReq();
        req.setId("own");
        req.setName("Example");
        req.setEmailHeaderBannerEnabled(true);
        req.setEmailFooterBannerEnabled(true);
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            service.updateCurrentBrand(req, null, null, null, null, null, null, header, footer);
            assertTrue(service.findCurrentBrand().isHasEmailHeaderBanner());
            assertTrue(service.findCurrentBrand().isHasEmailFooterBanner());
            req.setEmailHeaderBannerEnabled(false);
            req.setEmailFooterBannerEnabled(null);
            service.update(req, null, null, null, null, null, null, null, null);
            assertFalse(own.isEmailHeaderBannerEnabled());
            assertTrue(own.isEmailFooterBannerEnabled());
            assertEquals("header.png", own.getEmailHeaderBannerPath());
            assertEquals("footer.png", own.getEmailFooterBannerPath());
            verify(logos, never()).deleteAfterCommit(any());
            service.updateCurrentBrand(req, null, null, null, null, null, null, null, replacement);
            assertEquals("replacement.png", own.getEmailFooterBannerPath());
            assertEquals("header.png", own.getEmailHeaderBannerPath());
            req.setRemoveEmailHeaderBanner(true);
            assertThrows(IllegalArgumentException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null, null, header, null));
            service.updateCurrentBrand(req, null, null, null, null, null, null, null, null);
            assertNull(own.getEmailHeaderBannerPath());
            assertEquals("replacement.png", own.getEmailFooterBannerPath());
            verify(logos).deleteAfterCommit("header.png");
        }
    }

    @Test
    void currentBrandReadsAndUpdatesOnlyAuthenticatedTenantAndPreservesType() {
        Tenant own = new Tenant();
        own.setId(1L);
        own.setPublicId("own");
        own.setOwnerId(99L);
        own.setType(TenantType.OWNER);
        own.setName("Original");
        TenantSmtpAccount smtp = new TenantSmtpAccount();
        smtp.setHost("smtp.example.test");
        smtp.setUsername("account@example.test");
        own.getSmtpAccounts().add(smtp);
        Tenant other = new Tenant();
        other.setId(3L);
        other.setPublicId("other-tenant");
        other.setOwnerId(99L);
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(repository.findByDeactivatedFalseAndPublicId("own")).thenReturn(Optional.of(own));
        when(repository.findByDeactivatedFalseAndPublicId("other-tenant")).thenReturn(Optional.of(other));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TenantReq req = new TenantReq();
        req.setId("other-tenant");
        req.setName("Changed");
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals("own", service.findCurrentBrand().getId());
            assertEquals("account@example.test", service.findCurrentBrand().getSmtpAccounts().get(0).getUsername());
            assertThrows(InternalServerException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null));
            verify(repository, never()).save(any());
            req.setId("own");
            req.setSubscriptionTier(SubscriptionTier.PRO);
            assertThrows(IllegalArgumentException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null));
            assertEquals(SubscriptionTier.CORE, own.getSubscriptionTier());
            req.setSubscriptionTier(null);
            assertEquals("own", service.updateCurrentBrand(req, null, null, null, null, null));
        }
        assertEquals("Changed", own.getName());
        assertEquals(TenantType.OWNER, own.getType());
    }

    @Test
    void downgradingClearsAdvancedImagesAndBrandCannotUploadOnCore() {
            Tenant own = new Tenant();
            own.setId(1L);
            own.setPublicId("own");
            own.setOwnerId(2L);
            own.setSubscriptionTier(SubscriptionTier.PLUS);
            own.setFaviconPath("favicon.png");
            own.setLoginSidebarPath("sidebar.png");
            own.setMenubarLogoPath("menubar.png");
            own.setCustomizeSidebar(true);
            when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
            when(repository.findByDeactivatedFalseAndPublicId("own")).thenReturn(Optional.of(own));
            when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
            TenantReq req = new TenantReq();
            req.setId("own");
            req.setName("Example");
            req.setSubscriptionTier(SubscriptionTier.CORE);
            try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                auth.when(AuthService::getLoggedInUser).thenReturn(user);
                service.update(req, null, null, null, null, null);
                assertNull(own.getFaviconPath());
                assertNull(own.getLoginSidebarPath());
                assertNull(own.getMenubarLogoPath());
                verify(logos).deleteAfterCommit("favicon.png");
                verify(logos).deleteAfterCommit("sidebar.png");
                verify(logos).deleteAfterCommit("menubar.png");
                assertThrows(IllegalArgumentException.class, () -> service.updateCurrentBrand(req, null, null, null,
                        new org.springframework.mock.web.MockMultipartFile("favicon", new byte[] {1}), null));
            }
    }

    @Test
    void clearingAdvancedImagesIsExplicitAndRejectsConflictingUploads() {
                Tenant own = new Tenant();
                own.setId(1L);
                own.setPublicId("own");
                own.setOwnerId(2L);
                own.setSubscriptionTier(SubscriptionTier.PLUS);
                own.setFaviconPath("favicon.png");
                own.setLoginSidebarPath("sidebar.png");
                own.setMenubarLogoPath("menubar.png");
                own.setCustomizeSidebar(true);
                when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
                when(repository.findByDeactivatedFalseAndPublicId("own")).thenReturn(Optional.of(own));
                when(repository.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));
                TenantReq req = new TenantReq();
                req.setId("own");
                req.setName("Example");
                try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
                    auth.when(AuthService::getLoggedInUser).thenReturn(user);
                    service.updateCurrentBrand(req, null, null, null, null, null);
                    assertEquals("favicon.png", own.getFaviconPath());
                    assertEquals("sidebar.png", own.getLoginSidebarPath());
                    req.setRemoveFavicon(true);
                    assertThrows(IllegalArgumentException.class, () -> service.updateCurrentBrand(req, null, null, null,
                            new org.springframework.mock.web.MockMultipartFile("favicon", new byte[] {1}), null));
                    verify(logos, never()).deleteAfterCommit(any());
                    assertThrows(CustomException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null));
                    assertEquals("favicon.png", own.getFaviconPath());
                    assertEquals("sidebar.png", own.getLoginSidebarPath());
                    verify(logos, never()).deleteAfterCommit("favicon.png");
                    req.setRemoveFavicon(false);
                    req.setRemoveMenubarLogo(true);
                    assertThrows(CustomException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null));
                    req.setRemoveMenubarLogo(false);
                    req.setRemoveLoginSidebar(true);
                    service.update(req, null, null, null, null, null);
                    assertNull(own.getLoginSidebarPath());
                    verify(logos).deleteAfterCommit("sidebar.png");
            }
    }

    @Test
    void currentBrandImagesResolveFromAuthenticatedTenant() {
        Tenant own = new Tenant();
        own.setJobPostingLogoPath("job.png");
        own.setHeaderLogoPath("header.png");
        own.setBannerPath("banner.png");
        own.setEmailHeaderBannerPath("email-header.png");
        own.setEmailFooterBannerPath("email-footer.png");
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(logos.getPath(any())).thenAnswer(invocation -> Path.of(invocation.getArgument(0, String.class)));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals(Path.of("job.png"), service.findCurrentBrandImage(JOB_POSTING));
            assertEquals(Path.of("header.png"), service.findCurrentBrandImage(HEADER));
            assertEquals(Path.of("banner.png"), service.findCurrentBrandImage(BANNER));
            assertEquals(Path.of("email-header.png"), service.findCurrentBrandImage(EMAIL_HEADER_BANNER));
            assertEquals(Path.of("email-footer.png"), service.findCurrentBrandImage(EMAIL_FOOTER_BANNER));
            when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.empty());
            assertThrows(InternalServerException.class, service::findCurrentBrand);
        }
    }

    @Test
    void logoutPathUsesOnlyTheAuthenticatedActiveClientTenant() {
        Tenant own = new Tenant();
        own.setType(TenantType.CLIENT);
        own.setJobBoardPath("own-board");
        own.setJobBoardEnabled(true);
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals("own-board", service.findCurrentJobBoardPath());
            own.setJobBoardEnabled(false);
            assertNull(service.findCurrentJobBoardPath());
            own.setJobBoardEnabled(true);
            own.setJobBoardPath(null);
            assertNull(service.findCurrentJobBoardPath());
            own.setJobBoardPath("not-a-client");
            own.setType(TenantType.OWNER);
            assertNull(service.findCurrentJobBoardPath());
            when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.empty());
            assertThrows(InternalServerException.class, service::findCurrentJobBoardPath);
            verify(repository, never()).findByDeactivatedFalseAndId(3L);
        }
    }

    @Test
    void paidTiersAllowDefaultOrRequireBothCustomizedImages() {
        Tenant own = new Tenant();
        own.setId(1L);
        own.setPublicId("own");
        own.setOwnerId(2L);
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(repository.findByDeactivatedFalseAndPublicId("own")).thenReturn(Optional.of(own));
        when(repository.save(any(Tenant.class))).thenAnswer(invocation -> {
            Tenant saved = invocation.getArgument(0);
            if (saved.getPublicId() == null) saved.setPublicId("created");
            return saved;
        });
        var icon = new org.springframework.mock.web.MockMultipartFile("favicon", "icon.png", "image/png", new byte[] {1});
        var menubar = new org.springframework.mock.web.MockMultipartFile("menubarLogo", "logo.png", "image/png", new byte[] {1});
        when(logos.store(eq(icon), any(), eq(FAVICON))).thenReturn("favicon.png");
        when(logos.store(eq(menubar), any(), eq(MENUBAR))).thenReturn("menubar.png");
        TenantReq req = new TenantReq();
        req.setId("own");
        req.setName("Example");
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            for (SubscriptionTier tier : List.of(SubscriptionTier.PLUS, SubscriptionTier.PRO)) {
                req.setSubscriptionTier(tier);
                assertEquals("created", service.create(req, null, null, null, null, null));
                assertThrows(CustomException.class, () -> service.create(req, null, null, null, icon, null));
                assertThrows(CustomException.class, () -> service.create(req, null, null, null, null, null, menubar));
                req.setCustomizeSidebar(true);
                assertThrows(CustomException.class, () -> service.create(req, null, null, null, null, null));
                assertEquals("created", service.create(req, null, null, null, icon, null, menubar));
                assertThrows(CustomException.class, () -> service.update(req, null, null, null, null, null));
                own.setSubscriptionTier(SubscriptionTier.CORE);
                assertEquals("own", service.update(req, null, null, null, icon, null, menubar));
                own.setFaviconPath(null);
                req.setSubscriptionTier(null);
                assertThrows(CustomException.class, () -> service.updateCurrentBrand(req, null, null, null, null, null));
                assertEquals("own", service.updateCurrentBrand(req, null, null, null, icon, null));
                assertEquals("own", service.updateCurrentBrand(req, null, null, null, null, null));
                req.setCustomizeSidebar(false);
                assertEquals("own", service.updateCurrentBrand(req, null, null, null, null, null));
                assertEquals("favicon.png", own.getFaviconPath());
                assertEquals("menubar.png", own.getMenubarLogoPath());
                assertFalse(own.isCustomizeSidebar());
                verify(logos, never()).deleteAfterCommit(any());
                own.setFaviconPath(null);
                own.setMenubarLogoPath(null);
                own.setSubscriptionTier(SubscriptionTier.CORE);
                req.setCustomizeSidebar(null);
            }
        }
    }

    @Test
    void sidebarBrandingUsesAuthenticatedTenantAndOnlyPaidImages() {
        Tenant own = new Tenant();
        own.setType(TenantType.CLIENT);
        own.setJobBoardPath("own-brand");
        own.setSubscriptionTier(SubscriptionTier.PRO);
        own.setCustomizeSidebar(true);
        own.setHeaderLogoPath("12345678-1234-1234-1234-123456789abc.svg");
        own.setMenubarLogoPath("12345678-1234-1234-1234-123456789aaa.svg");
        own.setFaviconPath("12345678-1234-1234-1234-123456789def.png");
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            var userBranding = service.findCurrentUserBranding("");
            var branding = userBranding.sidebarBranding();
            assertEquals(SubscriptionTier.PRO, branding.subscriptionTier());
            assertTrue(branding.headerLogoUrl().endsWith(own.getMenubarLogoPath()));
            assertTrue(branding.faviconUrl().endsWith(own.getFaviconPath()));
            assertEquals("own-brand", userBranding.path());
            assertFalse(userBranding.jobBoardEnabled());
            own.setJobBoardEnabled(true);
            assertTrue(service.findCurrentUserBranding("").jobBoardEnabled());
            own.setType(TenantType.OWNER);
            assertEquals("", service.findCurrentUserBranding("").path());
            assertFalse(service.findCurrentUserBranding("").jobBoardEnabled());
            own.setCustomizeSidebar(false);
            assertNull(service.findCurrentUserBranding("").sidebarBranding().headerLogoUrl());
            assertNull(service.findCurrentUserBranding("").sidebarBranding().faviconUrl());
            own.setSubscriptionTier(SubscriptionTier.CORE);
            assertNull(service.findCurrentUserBranding("").sidebarBranding().headerLogoUrl());
            assertNull(service.findCurrentUserBranding("").sidebarBranding().faviconUrl());
        }
    }
}
