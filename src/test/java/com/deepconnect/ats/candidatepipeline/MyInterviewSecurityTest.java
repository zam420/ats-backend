package com.deepconnect.ats.candidatepipeline;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.deepconnect.ats.candidate.controller.CandidateApplicationController;
import com.deepconnect.ats.candidate.controller.CandidateEvaluationController;
import com.deepconnect.ats.candidate.controller.MyInterviewController;
import com.deepconnect.ats.candidate.dto.CandidateEvaluationDto;
import com.deepconnect.ats.candidate.service.CandidateApplicationService;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationService;
import com.deepconnect.ats.candidatepipeline.service.CandidatePipelineService;
import com.deepconnect.ats.candidatepipeline.service.MyInterviewService;

class MyInterviewSecurityTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean CandidateApplicationService applications() { return mock(CandidateApplicationService.class); }
        @Bean CandidateEvaluationService evaluations() { return mock(CandidateEvaluationService.class); }
        @Bean CandidatePipelineService pipeline() { return mock(CandidatePipelineService.class); }
        @Bean MyInterviewService interviews() { return mock(MyInterviewService.class); }
        @Bean CandidateApplicationController applicationController(CandidateApplicationService s, CandidatePipelineService p) { return new CandidateApplicationController(s, p); }
        @Bean CandidateEvaluationController evaluationController(CandidateEvaluationService s) { return new CandidateEvaluationController(s); }
        @Bean MyInterviewController myInterviewController(MyInterviewService s) { return new MyInterviewController(s); }
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void evaluationDirectoryRequiresJobCreationPermission() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var apps = context.getBean(CandidateApplicationController.class);
            for (String authority : List.of("jps", "itvs")) {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        "user", null, List.of(new SimpleGrantedAuthority(authority))));
                assertThrows(AccessDeniedException.class, apps::evaluations);
            }
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("jpc"))));
            apps.evaluations();
            verify(context.getBean(CandidatePipelineService.class)).evaluationDirectory();
        }
    }

    @Test
    void interviewerPermissionIsLimitedToReadAndOwnFeedbackEndpoints() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var apps = context.getBean(CandidateApplicationController.class);
            var evaluations = context.getBean(CandidateEvaluationController.class);
            var interviews = context.getBean(MyInterviewController.class);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("itvs"))));
            apps.get("candidate");
            evaluations.get("candidate");
            evaluations.feedback("candidate", "round");
            evaluations.submittedFeedback("candidate", "round", "other");
            evaluations.saveFeedbackDraft("candidate", "round", new CandidateEvaluationDto.FeedbackRequest(null, null, null, null));
            interviews.list();
            assertThrows(AccessDeniedException.class, () -> apps.findAllAsList("job"));
            assertThrows(AccessDeniedException.class, () -> evaluations.schedule("candidate", "round",
                    new CandidateEvaluationDto.ScheduleRequest(Instant.now(), 30,
                            com.deepconnect.ats.candidatepipeline.enums.EvaluationLocationType.ONLINE, null)));
            assertThrows(AccessDeniedException.class, () -> evaluations.cancelRound("candidate", "round"));
            assertThrows(AccessDeniedException.class, () -> evaluations.interviewers("candidate", "round",
                    new CandidateEvaluationDto.InterviewersRequest(List.of())));
            assertThrows(AccessDeniedException.class, () -> evaluations.decision("candidate", null));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("jps"))));
            assertThrows(AccessDeniedException.class, interviews::list);
        }
    }
}
