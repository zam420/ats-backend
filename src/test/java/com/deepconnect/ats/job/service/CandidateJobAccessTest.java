package com.deepconnect.ats.job.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.evaluationplan.service.EvaluationPlanService;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.repo.*;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.jobapplication.service.JobApplicationService;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineService;
import com.deepconnect.ats.screeningquestionsform.service.ScreeningQuestionsFormService;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.user.service.UserServiceV2;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CandidateJobAccessTest {
    private final JobPositionRepository positions = mock(JobPositionRepository.class);
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final JobPositionService service = new JobPositionService(
        mock(EvaluationPlanService.class), mock(RecruitmentPipelineService.class), mock(JobPositionAccessService.class),
        mock(ScreeningQuestionsFormService.class), mock(JobApplicationService.class),
        mock(UserServiceV2.class), mock(EnumsResService.class), mock(com.deepconnect.ats.emailtemplates.service.EmailTemplateService.class),
        positions, mock(JobEvaluationPlanRoundRepository.class), mock(JobRecruitmentPipelineRoundRepository.class), 
        mock(JobScreeningQuestionRepository.class), applications, mock(com.deepconnect.ats.department.repo.DepartmentRepository.class)
        );

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsEmployerBrandingForOpenJob() {
        Tenant tenant = new Tenant();
        tenant.setName("Employer");
        String logoName = "12345678-1234-1234-1234-123456789abc.png";
        tenant.setJobPostingLogoPath(logoName);
        JobPosition job = new JobPosition();
        job.setId(11L);
        job.setTenant(tenant);
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("job", JobStatus.OPEN)).thenReturn(Optional.of(job));

        var result = service.findByPublicIdForCandidate("job");
        assertEquals("Employer", result.getCompanyName());
        assertTrue(result.isCompanyHasLogo());
        assertEquals("/api/public/tenant-logos/" + logoName, result.getCompanyLogoUrl());
        assertEquals(logoName, service.findLogoForCandidate("job"));
        when(positions.findAll(any(Specification.class), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(job)));
        ReflectionTestUtils.setField(service, "publicLogoBaseUrl", "https://cdn.example.com/");
        var summary = service.findAllForCandidate(new JobPositionSearchQuery()).getDataList().get(0);
        assertEquals("https://cdn.example.com/api/public/tenant-logos/" + logoName, summary.getCompanyLogoUrl());
    }

    @Test
    void showsOnlyTheAuthenticatedCandidatesApplicationDateOnListsAndDetails() {
        var permission = new SimpleGrantedAuthority("jpsc");
        var user = new LoggedInUserDetails(2L, 7L, "user", "user@example.com", "user", false, false, List.of(permission));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        Tenant tenant = new Tenant();
        tenant.setName("Employer");
        JobPosition applied = new JobPosition();
        applied.setId(11L);
        applied.setPublicId("applied");
        applied.setTenant(tenant);
        JobPosition other = new JobPosition();
        other.setId(12L);
        other.setTenant(tenant);
        LocalDateTime date = LocalDateTime.of(2026, 12, 1, 10, 30);
        var row = mock(JobApplicationRepository.PositionApplicationDate.class);
        when(row.getJobPositionId()).thenReturn(11L);
        when(row.getAppliedAt()).thenReturn(date);
        when(applications.findApplicationDates(eq(7L), anyCollection())).thenReturn(List.of(row));
        when(positions.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(applied, other)));
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("applied", JobStatus.OPEN))
                .thenReturn(Optional.of(applied));

        var list = service.findAllForCandidate(new JobPositionSearchQuery()).getDataList();
        assertEquals(date, list.get(0).getAppliedAt());
        assertNull(list.get(1).getAppliedAt());
        assertEquals(date, service.findByPublicIdForCandidate("applied").getAppliedAt());
        verify(applications).findApplicationDates(7L, List.of(11L, 12L));
        verify(applications).findApplicationDates(7L, List.of(11L));

        var anotherUser = new LoggedInUserDetails(2L, 8L, "other", "other@example.com", "other", false, false, List.of(permission));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(anotherUser, null, anotherUser.getAuthorities()));
        assertNull(service.findByPublicIdForCandidate("applied").getAppliedAt());
        verify(applications).findApplicationDates(8L, List.of(11L));
    }

    @Test
    void doesNotLookUpApplicationDatesForAnonymousOrNonCandidateUsers() {
        Tenant tenant = new Tenant();
        tenant.setName("Employer");
        JobPosition job = new JobPosition();
        job.setId(11L);
        job.setTenant(tenant);
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("job", JobStatus.OPEN)).thenReturn(Optional.of(job));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of()));
        assertNull(service.findByPublicIdForCandidate("job").getAppliedAt());
        var user = new LoggedInUserDetails(2L, 7L, "user", "user@example.com", "user", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        assertNull(service.findByPublicIdForCandidate("job").getAppliedAt());
        verifyNoInteractions(applications);
    }

    @Test
    void rejectsJobsNotAvailableAsOpen() {
        var user = new LoggedInUserDetails(2L, 1L, "user", "user@example.com", "user name", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("job", JobStatus.OPEN)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> service.findByPublicIdForCandidate("job"));
        assertThrows(RuntimeException.class, () -> service.findLogoForCandidate("job"));
    }

    @Test
    void missingJobDoesNotRequireAnAuthenticatedUser() {
        when(positions.findByPublicIdAndStatusAndDeactivatedFalse("missing", JobStatus.OPEN))
                .thenReturn(Optional.empty());
        var error = assertThrows(com.deepconnect.ats.common.exception.InternalServerException.class,
                () -> service.findByPublicIdForCandidate("missing"));
        assertTrue(error.getLogMessage().contains("missing"));
    }
}
