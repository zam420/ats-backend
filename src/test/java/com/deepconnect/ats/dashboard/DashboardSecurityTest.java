package com.deepconnect.ats.dashboard;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.dashboard.controller.DashboardController;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.dashboard.service.DashboardService;

@SpringJUnitConfig(DashboardSecurityTest.Config.class)
class DashboardSecurityTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean DashboardService service() { return mock(DashboardService.class); }
        @Bean EnumsResService enums() { return mock(EnumsResService.class); }
        @Bean DashboardController controller(DashboardService service, EnumsResService enums) {
            return new DashboardController(service, enums);
        }
    }

    @Autowired DashboardController controller;
    @Autowired DashboardService service;
    @Autowired EnumsResService enums;

    @BeforeEach
    void resetMocks() { reset(service, enums); }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void hraStatisticsRequireHraPermission() {
        authenticate("dash");
        assertNotNull(controller.periods());
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        authenticate("dashrec");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        verifyNoInteractions(service);
        authenticate("dashhra");
        when(enums.resolve(eq(1), any(StatisticsPeriod[].class))).thenReturn(StatisticsPeriod.ONE_WEEK);
        assertNotNull(controller.getDashboard(1));
        verify(service).getDashboard(StatisticsPeriod.ONE_WEEK);
    }

    @Test
    void recruiterStatisticsRequireRecruiterPermission() {
        authenticate("dash");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        authenticate("dashhra");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        verifyNoInteractions(service);
        authenticate("dashrec");
        when(enums.resolve(eq(1), any(StatisticsPeriod[].class))).thenReturn(StatisticsPeriod.ONE_WEEK);
        assertNotNull(controller.getDashboard(1));
        verify(service).getDashboard(StatisticsPeriod.ONE_WEEK);
    }

    @Test
    void hiringManagerStatisticsRequireHiringManagerPermission() {
        authenticate("dash");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        authenticate("dashrec");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        authenticate("dashhra");
        assertThrows(AccessDeniedException.class, () -> controller.getDashboard(1));
        verifyNoInteractions(service);
        authenticate("dashhm");
        when(enums.resolve(eq(1), any(StatisticsPeriod[].class))).thenReturn(StatisticsPeriod.ONE_WEEK);
        assertNotNull(controller.getDashboard(1));
        verify(service).getDashboard(StatisticsPeriod.ONE_WEEK);
    }

    private void authenticate(String... permissions) {
        var authorities = java.util.Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", null, authorities));
    }
}
