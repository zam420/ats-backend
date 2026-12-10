package com.deepconnect.ats.job.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.service.JobPositionService;

@SpringJUnitConfig(JobsPublicAccessTest.Config.class)
@TestPropertySource(properties = {
        "plans.maxRounds=10", "screeningQuestionsForms.maxControls=10",
        "screeningQuestionsForms.rtLabelMaxLength=100", "screeningQuestionsForms.nonRTLabelMaxLength=100",
        "jobPosition.shortDescriptionMaxWords=100"
})
class JobsPublicAccessTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean JobPositionService jobs() { return mock(JobPositionService.class); }
        @Bean JobsController controller(JobPositionService jobs) { return new JobsController(jobs); }
    }

    @Autowired JobsController controller;
    @Autowired JobPositionService jobs;

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void anonymousVisitorsCanBrowseJobsAndFilters() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymous", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        var query = new JobPositionSearchQuery();
        assertNotNull(controller.findAll(query));
        assertNotNull(controller.findById("job"));
        assertNotNull(controller.getFiltersForCandidates());
        verify(jobs).findAllForCandidate(query);
        verify(jobs).findByPublicIdForCandidate("job");
        verify(jobs).getFiltersForCandidates();
    }
}
