package com.deepconnect.ats.dashboard;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.dashboard.dto.DashboardRes;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.dashboard.repo.DashboardRepository;
import com.deepconnect.ats.dashboard.service.DashboardService;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;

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
        when(repository.countPublished(eq(7L), any(), any())).thenReturn(10L, 5L);
        var counts = List.of(
                stage(RecruitmentPipelineRoundType.APPLIED, 3),
                stage(RecruitmentPipelineRoundType.CUSTOM, 2),
                stage(RecruitmentPipelineRoundType.ONBOARDED, 4));
        when(repository.countOpenApplicationsByStage(7L)).thenReturn(counts);
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.hra(StatisticsPeriod.ONE_WEEK);

        assertEquals(10, result.getNewJobs().getCount());
        assertEquals(5, result.getNewJobs().getDifference());
        assertEquals(100.0, result.getNewJobs().getPercentage());
        assertNull(result.getClosedJobs().getDifference());
        assertEquals(5, result.getActiveApplications());
        assertEquals(6, result.getStages().size());
        assertEquals(0, result.getStages().get(5).getCount());
        var starts = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        var ends = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository, times(2)).countPublished(eq(7L), starts.capture(), ends.capture());
        assertEquals(starts.getAllValues().get(0), ends.getAllValues().get(1));
        assertEquals(starts.getAllValues().get(0).minusWeeks(1), starts.getAllValues().get(1));
        verify(repository).countActiveJobs(7L);
    }

    @Test
    void hidesComparisonWhenPreviousCountIsZero() {
        var change = new DashboardRes.Change(8, 0);
        assertNull(change.getDifference());
        assertNull(change.getPercentage());
    }

    @Test
    void monthlyPeriodsUseCalendarMonths() {
        var end = LocalDateTime.of(2026, 3, 31, 12, 0);
        var start = StatisticsPeriod.ONE_MONTH.cutoff(end);
        assertEquals(LocalDateTime.of(2026, 2, 28, 12, 0), start);
        assertEquals(LocalDateTime.of(2026, 1, 28, 12, 0), StatisticsPeriod.ONE_MONTH.cutoff(start));
    }

    private DashboardRepository.StageCount stage(RecruitmentPipelineRoundType type, long count) {
        var stage = mock(DashboardRepository.StageCount.class);
        when(stage.getType()).thenReturn(type);
        when(stage.getTotal()).thenReturn(count);
        return stage;
    }
}
