package com.deepconnect.ats.candidatepipeline;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.candidate.controller.MyInterviewController;
import com.deepconnect.ats.candidate.dto.MyInterviewDto;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationFeedback;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationFeedbackRepository;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.candidatepipeline.service.MyInterviewService;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobRecruitmentPipelineRound;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

class MyInterviewServiceTest {
    private final CandidateEvaluationRoundRepository rounds = mock(CandidateEvaluationRoundRepository.class);
    private final CandidateEvaluationFeedbackRepository feedbacks = mock(CandidateEvaluationFeedbackRepository.class);
    private final JobRecruitmentPipelineRoundRepository stages = mock(JobRecruitmentPipelineRoundRepository.class);
    private final MyInterviewService service = new MyInterviewService(rounds, feedbacks, stages);

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void endpointReturnsTheWrappedArrayContract() throws Exception {
        var mocked = mock(MyInterviewService.class);
        when(mocked.list()).thenReturn(List.of(new MyInterviewDto("job", "Engineer", "candidate", "Ada",
                "round", "Interview", Instant.parse("2020-01-01T00:00:00Z"), null,
                CandidateEvaluationStatus.CANCELLED, "CANCELLED", false)));
        var mapper = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var mvc = MockMvcBuilders.standaloneSetup(new MyInterviewController(mocked))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        mvc.perform(get("/api/my-interviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result[0].candidate_id").value("candidate"))
                .andExpect(jsonPath("$.result[0].status").value(6))
                .andExpect(jsonPath("$.result[0].status_name").value("CANCELLED"))
                .andExpect(jsonPath("$.result[0].feedback_submitted").value(false))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"duration_minutes\":null")));
    }

    @Test
    void scheduledAssignedRoundsExposeOwnFeedbackAndEffectiveStatusWithoutWriting() throws Exception {
        var authorities = List.of(new SimpleGrantedAuthority("itvs"));
        var user = new LoggedInUserDetails(2L, 3L, "me", "me@example.com", "Me", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
        var job = new JobPosition();
        job.setId(5L); job.setPublicId("job"); job.setTenantId(2L); job.setTitle("Engineer");
        var app = new JobApplication();
        app.setId(7L); app.setPublicId("application"); app.setJobPosition(job); app.setFirstName("Ada");
        app.setLastName("Lovelace"); app.setEvaluationsInitialized(true); app.setRecruitmentPipelineStage(9L);
        var stage = new JobRecruitmentPipelineRound();
        stage.setId(9L); stage.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        var current = round(11L, 0, CandidateEvaluationStatus.SCHEDULED, "me");
        var cancelled = round(12L, 1, CandidateEvaluationStatus.CANCELLED, "me");
        cancelled.setDurationMinutes(null);
        var completed = round(13L, 2, CandidateEvaluationStatus.COMPLETED, "me");
        completed.setResult(EvaluationResult.HIRE);
        var completedWithoutFeedback = round(15L, 3, CandidateEvaluationStatus.COMPLETED, "me");
        completedWithoutFeedback.setResult(EvaluationResult.HIRE);
        var other = round(14L, 4, CandidateEvaluationStatus.SCHEDULED, "other");
        var foreignJob = new JobPosition(); foreignJob.setTenantId(99L);
        var foreign = new JobApplication(); foreign.setJobPosition(foreignJob);
        when(rounds.findScheduledForTenant(2L)).thenReturn(List.of(
                new Object[] {current, app}, new Object[] {cancelled, app}, new Object[] {completed, app},
                new Object[] {completedWithoutFeedback, app}, new Object[] {other, app}, new Object[] {current, foreign}));
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(current, cancelled, completed, completedWithoutFeedback, other));
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(stage));
        var mine = new CandidateEvaluationFeedback(); mine.setCandidateEvaluationRoundId(13L); mine.setInterviewerId("me"); mine.setSubmitted(true);
        var theirs = new CandidateEvaluationFeedback(); theirs.setCandidateEvaluationRoundId(11L); theirs.setInterviewerId("other"); theirs.setSubmitted(true);
        when(feedbacks.findByCandidateEvaluationRoundIdInAndSubmittedTrue(List.of(11L, 12L, 13L, 15L)))
                .thenReturn(List.of(mine, theirs));
        var result = service.list();
        assertEquals(4, result.size());
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, result.get(0).status());
        assertFalse(result.get(0).feedbackSubmitted());
        assertEquals(CandidateEvaluationStatus.CANCELLED, result.get(1).status());
        assertNull(result.get(1).durationMinutes());
        assertEquals(CandidateEvaluationStatus.COMPLETED, result.get(2).status());
        assertTrue(result.get(2).feedbackSubmitted());
        assertEquals(CandidateEvaluationStatus.COMPLETED, result.get(3).status());
        assertFalse(result.get(3).feedbackSubmitted());
        assertEquals(CandidateEvaluationStatus.SCHEDULED, current.getStatus());
        verify(rounds, never()).save(any());
        var json = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).valueToTree(result.get(1));
        assertEquals("application", json.get("candidate_id").asText());
        assertEquals("job", json.get("job_id").asText());
        assertEquals(6, json.get("status").asInt());
        assertEquals("CANCELLED", json.get("status_name").asText());
        assertTrue(json.get("duration_minutes").isNull());
        assertEquals("2020-01-01T00:00:00Z", json.get("scheduled_at").asText());
        current.setDurationMinutes(0);
        var invalid = service.list().get(0);
        assertEquals(0, invalid.durationMinutes());
        assertEquals(CandidateEvaluationStatus.SCHEDULED, invalid.status());
    }

    private static CandidateEvaluationRound round(Long id, int order, CandidateEvaluationStatus status, String interviewer) {
        var round = new CandidateEvaluationRound();
        round.setId(id); round.setPublicId("r" + id); round.setName("Interview"); round.setJobApplicationId(7L);
        round.setOrder(order); round.setStatus(status); round.setInterviewers(List.of(interviewer));
        round.setScheduledAt(Instant.parse("2020-01-01T00:00:00Z")); round.setDurationMinutes(30);
        return round;
    }
}
