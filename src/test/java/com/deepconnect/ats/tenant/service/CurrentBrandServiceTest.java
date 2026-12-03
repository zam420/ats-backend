package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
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
    void currentBrandReadsAndUpdatesOnlyAuthenticatedTenantAndPreservesType() {
        Tenant own = new Tenant();
        own.setId(1L);
        own.setPublicId("own");
        own.setOwnerId(99L);
        own.setType(TenantType.OWNER);
        own.setName("Original");
        own.setSmtpHost("smtp.example.test");
        own.setSmtpUsername("account@example.test");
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
            assertEquals("account@example.test", service.findCurrentBrand().getSmtpSettings().getUsername());
            assertThrows(InternalServerException.class, () -> service.update(req, null, null, null));
            verify(repository, never()).save(any());
            req.setId("own");
            assertEquals("own", service.update(req, null, null, null));
        }
        assertEquals("Changed", own.getName());
        assertEquals(TenantType.OWNER, own.getType());
    }

    @Test
    void currentBrandImagesResolveFromAuthenticatedTenant() {
        Tenant own = new Tenant();
        own.setJobPostingLogoPath("job.png");
        own.setHeaderLogoPath("header.png");
        own.setBannerPath("banner.png");
        when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(own));
        when(logos.getPath(any())).thenAnswer(invocation -> Path.of(invocation.getArgument(0, String.class)));
        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertEquals(Path.of("job.png"), service.findCurrentBrandImage(JOB_POSTING));
            assertEquals(Path.of("header.png"), service.findCurrentBrandImage(HEADER));
            assertEquals(Path.of("banner.png"), service.findCurrentBrandImage(BANNER));
            when(repository.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.empty());
            assertThrows(InternalServerException.class, service::findCurrentBrand);
        }
    }
}
