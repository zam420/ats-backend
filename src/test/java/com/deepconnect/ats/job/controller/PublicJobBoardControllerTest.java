package com.deepconnect.ats.job.controller;

import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.dto.JobPositionCandidateRes;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.service.JobPositionService;
import com.deepconnect.ats.jobapplication.service.JobApplicationService;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicJobBoardControllerTest {
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final JobPositionRepository positions = mock(JobPositionRepository.class);
    private final JobPositionService jobs = mock(JobPositionService.class);
    private final PublicJobBoardController controller = new PublicJobBoardController(
            tenants, positions, jobs, mock(JobApplicationService.class));

    private void board() {
        Tenant tenant = new Tenant();
        tenant.setId(42L);
        tenant.setPublicId("tenant-id");
        tenant.setJobBoardEnabled(true);
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndType("acme", TenantType.CLIENT))
                .thenReturn(Optional.of(tenant));
    }

    @Test
    void listOverridesClientCompanyFilterAndLimitsPageSize() {
        board();
        JobPositionSearchQuery query = new JobPositionSearchQuery();
        query.setCompanyId("other");
        var response = controller.jobs("acme", query);
        assertEquals("tenant-id", query.getCompanyId());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        verify(jobs).findAllForCandidate(query);
        query.setPageSize(101);
        assertThrows(ResponseStatusException.class, () -> controller.jobs("acme", query));
    }

    @Test
    void rejectsUnknownBoardAndOtherTenantsJobs() {
        assertThrows(ResponseStatusException.class, () -> controller.board("missing"));
        board();
        JobPosition job = new JobPosition();
        job.setTenantId(99L);
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("job", JobStatus.OPEN)).thenReturn(Optional.of(job));
        assertThrows(ResponseStatusException.class, () -> controller.job("acme", "job"));
        verifyNoInteractions(jobs);
    }

    @Test
    void disabledBoardRejectsAllPublicOperationsEvenWhenPathExists() {
        Tenant tenant = new Tenant();
        tenant.setJobBoardEnabled(false);
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndType("acme", TenantType.CLIENT))
                .thenReturn(Optional.of(tenant));
        assertThrows(ResponseStatusException.class, () -> controller.board("acme"));
        assertThrows(ResponseStatusException.class, () -> controller.filters("acme"));
        assertThrows(ResponseStatusException.class, () -> controller.jobs("acme", new JobPositionSearchQuery()));
        assertThrows(ResponseStatusException.class, () -> controller.job("acme", "job"));
        assertThrows(ResponseStatusException.class, () -> controller.apply("acme", "job", null, null));
        verifyNoInteractions(jobs, positions);
    }

    @Test
    void detailIsNotCacheable() {
        board();
        JobPosition job = new JobPosition();
        job.setTenantId(42L);
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("job", JobStatus.OPEN)).thenReturn(Optional.of(job));
        when(jobs.findByPublicIdForCandidate("job")).thenReturn(mock(JobPositionCandidateRes.class));
        assertEquals("no-store", controller.job("acme", "job").getHeaders().getCacheControl());
    }

    @Test
    void boardExposesSubscriptionAndFavicon() {
        Tenant tenant = new Tenant();
        tenant.setName("Acme");
        tenant.setJobBoardEnabled(true);
        tenant.setSubscriptionTier(SubscriptionTier.PLUS);
        tenant.setFaviconPath("12345678-1234-1234-1234-123456789abc.ico");
        tenant.setMenubarLogoPath("12345678-1234-1234-1234-123456789def.svg");
        tenant.setLoginSidebarPath("12345678-1234-1234-1234-123456789aaa.png");
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndType("acme", TenantType.CLIENT)).thenReturn(Optional.of(tenant));
        ReflectionTestUtils.setField(controller, "publicLogoBaseUrl", "");
        var result = controller.board("acme").getResult();
        assertEquals(SubscriptionTier.PLUS, result.subscriptionTier());
        assertEquals("/api/public/tenant-logos/12345678-1234-1234-1234-123456789abc.ico", result.faviconUrl());
        assertEquals("/api/public/tenant-logos/12345678-1234-1234-1234-123456789def.svg", result.menubarLogoUrl());
        assertEquals("/api/public/tenant-logos/12345678-1234-1234-1234-123456789aaa.png", result.loginSidebarUrl());
        tenant.setSubscriptionTier(SubscriptionTier.CORE);
        result = controller.board("acme").getResult();
        assertNull(result.menubarLogoUrl());
        assertNull(result.loginSidebarUrl());
    }
}
