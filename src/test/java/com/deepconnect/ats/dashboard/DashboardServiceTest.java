package com.deepconnect.ats.dashboard;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.dashboard.dto.DashboardRes;
import com.deepconnect.ats.dashboard.enums.DashboardScope;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.dashboard.repo.DashboardRepository;
import com.deepconnect.ats.dashboard.service.DashboardService;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;

class DashboardServiceTest {
    private final DashboardRepository repository = mock(DashboardRepository.class);
    private final LocalizationService localization = mock(LocalizationService.class);
    private final DashboardService service = new DashboardService(repository, localization);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usesTenantAndAdjacentPeriodsAndIncludesCustomStagesInActiveTotal() {
        var user = new LoggedInUserDetails(7L, 1L, "id", "email", "name", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        when(repository.countPublished(eq(7L), eq(DashboardScope.HRA.name()), eq(1L), eq("id"), any(), any())).thenReturn(10L, 5L);
        var counts = List.of(
                stage(RecruitmentPipelineRoundType.APPLIED, 3),
                stage(RecruitmentPipelineRoundType.CUSTOM, 2),
                stage(RecruitmentPipelineRoundType.ONBOARDED, 4));
        when(repository.countOpenApplicationsByStage(7L, DashboardScope.HRA.name(), 1L, "id")).thenReturn(counts);
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var pending = mock(DashboardRepository.EvaluationRoundCount.class);
        when(pending.getStatus()).thenReturn(CandidateEvaluationStatus.PENDING);
        when(pending.getTotal()).thenReturn(7L);
        when(pending.getMine()).thenReturn(2L);
        when(repository.countEvaluationRounds(eq(7L), eq(DashboardScope.HRA.name()), eq(1L), eq("id"), any(), any())).thenReturn(List.of(pending));
        when(repository.countCompletedEvaluations(eq(7L), eq(DashboardScope.HRA.name()), eq(1L), eq("id"), any(), any())).thenReturn(9L);
        when(repository.countMySubmittedFeedback(eq(7L), eq("id"), any(), any())).thenReturn(3L);
        when(repository.countMyPendingDecisions(eq(7L), eq(1L), any(), any())).thenReturn(4L);

        var result = service.getDashboard(StatisticsPeriod.ONE_WEEK);

        assertEquals(10, result.getNewJobs().getCount());
        assertEquals(5, result.getNewJobs().getDifference());
        assertEquals(100.0, result.getNewJobs().getPercentage());
        assertNull(result.getClosedJobs().getDifference());
        assertEquals(5, result.getActiveApplications());
        assertEquals(6, result.getStages().size());
        assertEquals(0, result.getStages().get(5).getCount());
        assertEquals(9, result.getEvaluations().getCompleted());
        assertEquals(7, result.getEvaluations().getPendingSchedules());
        assertEquals(0, result.getEvaluations().getScheduled());
        assertEquals(3, result.getMyInterviews().getCompleted());
        assertEquals(2, result.getMyInterviews().getPendingSchedules());
        assertEquals(4, result.getMyInterviews().getPendingHiringDecision());
        var starts = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        var ends = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository, times(2)).countPublished(eq(7L), eq(DashboardScope.HRA.name()), eq(1L), eq("id"), starts.capture(), ends.capture());
        assertEquals(starts.getAllValues().get(0), ends.getAllValues().get(1));
        assertEquals(starts.getAllValues().get(0).minusWeeks(1), starts.getAllValues().get(1));
        assertEquals(DayOfWeek.MONDAY, starts.getAllValues().get(0).getDayOfWeek());
        assertEquals(LocalTime.MIDNIGHT, starts.getAllValues().get(0).toLocalTime());
        assertEquals(starts.getAllValues().get(0).plusWeeks(1), ends.getAllValues().get(0));
        verify(repository).countActiveJobs(7L, DashboardScope.HRA.name(), 1L, "id");
        var instantStarts = org.mockito.ArgumentCaptor.forClass(Instant.class);
        var instantEnds = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(repository).countEvaluationRounds(eq(7L), eq(DashboardScope.HRA.name()), eq(1L), eq("id"), instantStarts.capture(), instantEnds.capture());
        assertEquals(starts.getAllValues().get(0).atZone(ZoneId.systemDefault()).toInstant(), instantStarts.getValue());
        assertEquals(ends.getAllValues().get(0).atZone(ZoneId.systemDefault()).toInstant(), instantEnds.getValue());
    }

    @Test
    void recruiterScopesJobStatisticsButKeepsMyInterviewsPersonal() {
        var user = new LoggedInUserDetails(7L, 1L, "id", "email", "name", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var scheduled = mock(DashboardRepository.EvaluationRoundCount.class);
        when(scheduled.getStatus()).thenReturn(CandidateEvaluationStatus.SCHEDULED);
        when(scheduled.getTotal()).thenReturn(2L);
        when(scheduled.getMine()).thenReturn(5L);
        when(repository.countEvaluationRounds(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any())).thenReturn(List.of(scheduled));
        when(repository.countMySubmittedFeedback(eq(7L), eq("id"), any(), any())).thenReturn(3L);
        when(repository.countMyPendingDecisions(eq(7L), eq(1L), any(), any())).thenReturn(4L);

        var result = service.getDashboard(StatisticsPeriod.ONE_WEEK);

        assertEquals(2, result.getEvaluations().getScheduled());
        assertEquals(5, result.getMyInterviews().getScheduled());
        assertEquals(3, result.getMyInterviews().getCompleted());
        assertEquals(4, result.getMyInterviews().getPendingHiringDecision());
        verify(repository, times(2)).countPublished(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository, times(2)).countClosedJobs(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository, times(2)).countNewApplications(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countActiveJobs(7L, DashboardScope.RECRUITER.name(), 1L, "id");
        verify(repository).countOpenApplicationsByStage(7L, DashboardScope.RECRUITER.name(), 1L, "id");
        verify(repository).countClosedApplications(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countOnboarded(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countCompletedEvaluations(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countPendingDecisions(eq(7L), eq(DashboardScope.RECRUITER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countMySubmittedFeedback(eq(7L), eq("id"), any(), any());
        verify(repository).countMyPendingDecisions(eq(7L), eq(1L), any(), any());
    }

    @Test
    void hiringManagerScopesJobStatisticsButKeepsMyInterviewsPersonal() {
        var user = new LoggedInUserDetails(7L, 1L, "id", "email", "name", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var scheduled = mock(DashboardRepository.EvaluationRoundCount.class);
        when(scheduled.getStatus()).thenReturn(CandidateEvaluationStatus.SCHEDULED);
        when(scheduled.getTotal()).thenReturn(2L);
        when(scheduled.getMine()).thenReturn(5L);
        when(repository.countEvaluationRounds(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any())).thenReturn(List.of(scheduled));
        when(repository.countMySubmittedFeedback(eq(7L), eq("id"), any(), any())).thenReturn(3L);
        when(repository.countMyPendingDecisions(eq(7L), eq(1L), any(), any())).thenReturn(4L);

        var result = service.getDashboard(StatisticsPeriod.ONE_WEEK);

        assertEquals(2, result.getEvaluations().getScheduled());
        assertEquals(5, result.getMyInterviews().getScheduled());
        assertEquals(3, result.getMyInterviews().getCompleted());
        assertEquals(4, result.getMyInterviews().getPendingHiringDecision());
        verify(repository, times(2)).countPublished(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository, times(2)).countClosedJobs(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository, times(2)).countNewApplications(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countActiveJobs(7L, DashboardScope.HIRING_MANAGER.name(), 1L, "id");
        verify(repository).countOpenApplicationsByStage(7L, DashboardScope.HIRING_MANAGER.name(), 1L, "id");
        verify(repository).countClosedApplications(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countOnboarded(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countCompletedEvaluations(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countPendingDecisions(eq(7L), eq(DashboardScope.HIRING_MANAGER.name()), eq(1L), eq("id"), any(), any());
        verify(repository).countMySubmittedFeedback(eq(7L), eq("id"), any(), any());
        verify(repository).countMyPendingDecisions(eq(7L), eq(1L), any(), any());
    }

    @Test
    void hidesComparisonWhenPreviousCountIsZero() {
        var change = new DashboardRes.Change(8, 0);
        assertNull(change.getDifference());
        assertNull(change.getPercentage());
    }

    @Test
    void calendarPeriodsIncludeFullDaysAndUseMondayWeekBoundaries() {
        var tuesday = LocalDateTime.of(2026, 12, 8, 17, 0);
        assertWindow(StatisticsPeriod.ONE_DAY, tuesday, "2026-12-08T00:00", "2026-12-09T00:00", "2026-12-07T00:00");
        assertWindow(StatisticsPeriod.ONE_WEEK, tuesday, "2026-12-07T00:00", "2026-12-14T00:00", "2026-11-30T00:00");
        assertWindow(StatisticsPeriod.TWO_WEEKS, tuesday, "2026-11-30T00:00", "2026-12-14T00:00", "2026-11-16T00:00");
        assertWindow(StatisticsPeriod.ONE_MONTH, tuesday, "2026-12-01T00:00", "2027-01-01T00:00", "2026-11-01T00:00");

        var sunday = LocalDateTime.of(2027, 1, 3, 23, 59);
        assertWindow(StatisticsPeriod.ONE_WEEK, sunday, "2026-12-28T00:00", "2027-01-04T00:00", "2026-12-21T00:00");
        assertWindow(StatisticsPeriod.TWO_WEEKS, sunday, "2026-12-21T00:00", "2027-01-04T00:00", "2026-12-07T00:00");
        assertWindow(StatisticsPeriod.ONE_WEEK, sunday.plusMinutes(1), "2027-01-04T00:00", "2027-01-11T00:00", "2026-12-28T00:00");
        assertWindow(StatisticsPeriod.ONE_MONTH, LocalDateTime.of(2024, 2, 29, 12, 0),
                "2024-02-01T00:00", "2024-03-01T00:00", "2024-01-01T00:00");
    }

    @Test
    void calendarPeriodLabelsUseLocalizedMessages() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("localization/enums/enums");
        messages.setDefaultEncoding("UTF-8");
        assertEquals("Today", messages.getMessage(StatisticsPeriod.ONE_DAY.getKey(), null, Locale.US));
        assertEquals("Current Calendar Week", messages.getMessage(StatisticsPeriod.ONE_WEEK.getKey(), null, Locale.US));
        assertEquals("Recent 2 Calendar Weeks", messages.getMessage(StatisticsPeriod.TWO_WEEKS.getKey(), null, Locale.US));
        assertEquals("Recent Calendar Month", messages.getMessage(StatisticsPeriod.ONE_MONTH.getKey(), null, Locale.US));
        assertEquals("Aujourd'hui", messages.getMessage(StatisticsPeriod.ONE_DAY.getKey(), null, Locale.FRANCE));
    }

    private void assertWindow(StatisticsPeriod period, LocalDateTime reference, String start, String end, String previousStart) {
        var actualStart = period.start(reference);
        assertEquals(LocalDateTime.parse(start), actualStart);
        assertEquals(LocalDateTime.parse(end), period.endExclusive(reference));
        assertEquals(LocalDateTime.parse(previousStart), period.start(actualStart.minusNanos(1)));
    }

    private DashboardRepository.StageCount stage(RecruitmentPipelineRoundType type, long count) {
        var stage = mock(DashboardRepository.StageCount.class);
        when(stage.getType()).thenReturn(type);
        when(stage.getTotal()).thenReturn(count);
        return stage;
    }
}
