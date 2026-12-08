package com.deepconnect.ats.jobapplication.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.time.LocalDateTime;
import java.sql.DriverManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.candidatepipeline.dto.MoveCandidateReq;
import com.deepconnect.ats.candidatepipeline.dto.RejectCandidateReq;
import com.deepconnect.ats.candidatepipeline.service.CandidatePipelineService;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationService;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationLocationType;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.department.repo.DepartmentRepository;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobRecruitmentPipelineRound;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobEvaluationPlanRoundRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.service.JobPositionAccessService;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;

class CandidatePipelineServiceTest {
    private final JobPositionRepository positions = mock(JobPositionRepository.class);
    private final JobRecruitmentPipelineRoundRepository stages = mock(JobRecruitmentPipelineRoundRepository.class);
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final JobPositionAccessService access = mock(JobPositionAccessService.class);
    private final CandidateEvaluationService evaluations = mock(CandidateEvaluationService.class);
    private final CandidateEvaluationRoundRepository evaluationRounds = mock(CandidateEvaluationRoundRepository.class);
    private final JobEvaluationPlanRoundRepository evaluationPlans = mock(JobEvaluationPlanRoundRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final CandidatePipelineService service = new CandidatePipelineService(positions, stages, applications, access,
            evaluations, evaluationRounds, evaluationPlans, users, departments);
    private final JobApplication application = new JobApplication();

    @BeforeEach
    void setUp() {
        var user = new LoggedInUserDetails(2L, 1L, "user", "user@example.com", "user name", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        JobPosition job = new JobPosition();
        job.setId(5L);
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(stage(10L, "a"), stage(11L, "b"), stage(12L, "c")));
        application.setRecruitmentPipelineStage(10L);
        when(applications.findByPublicIdAndJobPositionId("candidate", 5L)).thenReturn(Optional.of(application));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private JobRecruitmentPipelineRound stage(Long id, String publicId) {
        var stage = new JobRecruitmentPipelineRound();
        stage.setId(id);
        stage.setPublicId(publicId);
        stage.setOrder(id.intValue() - 10);
        stage.setRoundType(RecruitmentPipelineRoundType.APPLIED);
        stage.setName("Stage " + publicId);
        return stage;
    }

    @Test
    void pipelineJobListExcludesDraftsForAdminsAndAssignedUsers() {
        var draft = new JobPosition();
        draft.setPublicId("draft");
        draft.setStatus(JobStatus.DRAFT);
        var open = new JobPosition();
        open.setPublicId("open");
        open.setStatus(JobStatus.OPEN);
        var closed = new JobPosition();
        closed.setPublicId("closed");
        closed.setStatus(JobStatus.CLOSED);
        var jobs = List.of(draft, open, closed);
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(jobs);
        assertEquals(List.of("open", "closed"), service.jobs().stream().map(item -> item.getId()).toList());
        when(access.isUserInJobPositionAdminRole(any())).thenReturn(true);
        when(positions.findAllForTenantAdminAsList(2L)).thenReturn(jobs);
        assertEquals(List.of("open", "closed"), service.jobs().stream().map(item -> item.getId()).toList());
        when(positions.findAllForTenantAdminAsList(2L)).thenReturn(List.of(draft));
        assertTrue(service.jobs().isEmpty());
    }

    @Test
    void candidateDirectoryUsesOnlyAccessibleJobsAndPreservesClosedStageSnapshot() throws Exception {
        JobPosition job = new JobPosition();
        job.setId(5L);
        job.setPublicId("job-public");
        job.setTitle("Engineer");
        job.setStatus(com.deepconnect.ats.job.enums.JobStatus.OPEN);
        job.setDepartmentId(20L);
        var department = new Department();
        department.setId(20L);
        department.setName("Engineering");
        when(departments.findByTenantIdAndIdIn(eq(2L), any())).thenReturn(List.of(department));
        JobPosition otherJob = new JobPosition();
        otherJob.setId(6L);
        otherJob.setPublicId("other-job");
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of(job, otherJob));
        var stage = stage(10L, "a");
        stage.setJobPositionId(5L);
        stage.setRoundType(RecruitmentPipelineRoundType.ONBOARDED);
        when(stages.findByJobPositionIdIn(any())).thenReturn(List.of(stage));
        application.setJobPositionId(5L);
        application.setPublicId("application-public");
        application.setFirstName("Ada");
        application.setLastName("Lovelace");
        application.setPreferredName("A");
        application.setCountryCode("+44");
        application.setPhoneNumber("123");
        var closed = new JobApplication();
        closed.setJobPositionId(6L);
        closed.setFirstName("Grace");
        closed.setLastName("Hopper");
        closed.setClosed(true);
        closed.setClosedAtStageName("Old stage");
        closed.setClosedReason("Not available");
        closed.setConsiderForOtherOpenings(true);
        when(applications.findByJobPositionIdIn(any())).thenReturn(List.of(application, closed));

        var result = service.candidates();

        assertEquals(2, result.size());
        assertEquals("A Lovelace", result.get(0).name());
        assertEquals("+44 123", result.get(0).phone());
        assertEquals("ONBOARDED", result.get(0).stageType());
        assertEquals("Old stage", result.get(1).closedAtStageName());
        assertEquals("Not available", result.get(1).closedReason());
        assertTrue(result.get(1).considerForOtherOpenings());
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var json = mapper.valueToTree(result.get(0));
        assertEquals("job-public", json.get("job_id").asText());
        assertEquals("application-public", json.get("id").asText());
        assertEquals("other-job", result.get(1).jobId());
        assertEquals("ONBOARDED", json.get("stage_type").asText());
        assertEquals(1, json.get("job_status").asInt());
        assertEquals("Engineering", json.get("job_department").asText());
        assertEquals("Not available", mapper.valueToTree(result.get(1)).get("closed_reason").asText());
        assertNull(result.get(1).jobDepartment());
        verify(departments).findByTenantIdAndIdIn(eq(2L), argThat(ids -> ids.size() == 1 && ids.contains(20L)));
        verify(positions, never()).findAllForTenantAdminAsList(any());
        verify(applications).findByJobPositionIdIn(argThat(ids -> ids.size() == 2 && ids.contains(5L) && ids.contains(6L)));
        when(departments.findByTenantIdAndIdIn(eq(2L), any())).thenReturn(List.of());
        assertThrows(InternalServerException.class, service::candidates);
    }

    @Test
    void candidateDirectoryReturnsEmptyWithoutQueryingApplicationsWhenNoJobsAccessible() {
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of());
        assertTrue(service.candidates().isEmpty());
        verify(applications, never()).findByJobPositionIdIn(any());
    }

    @Test
    void evaluationDirectoryIncludesActiveOnboardedAndAllClosedEvaluationsAcrossAccessibleJobs() {
        var firstJob = new JobPosition();
        firstJob.setId(5L); firstJob.setPublicId("job-1"); firstJob.setTitle("Engineer");
        firstJob.setStatus(JobStatus.OPEN); firstJob.setDepartmentId(20L);
        var secondJob = new JobPosition();
        secondJob.setId(6L); secondJob.setPublicId("job-2"); secondJob.setTitle("Designer");
        secondJob.setStatus(JobStatus.CLOSED);
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of(firstJob, secondJob));
        var department = new Department(); department.setId(20L); department.setName("Engineering");
        when(departments.findByTenantIdAndIdIn(eq(2L), any())).thenReturn(List.of(department));
        var evaluating = stage(10L, "evaluating");
        evaluating.setJobPositionId(5L); evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        var hired = stage(11L, "hired"); hired.setJobPositionId(6L); hired.setRoundType(RecruitmentPipelineRoundType.HIRED);
        when(stages.findByJobPositionIdIn(any())).thenReturn(List.of(evaluating, hired));

        application.setId(7L); application.setJobPositionId(5L); application.setPublicId("active");
        application.setFirstName("Ada"); application.setLastName("Lovelace"); application.setPreferredName("A");
        application.setCountryCode("+44"); application.setPhoneNumber("123"); application.setCurrentLocation("London");
        application.setResumeName("cv.pdf"); application.setEvaluationsInitialized(true);
        var rejected = new JobApplication();
        rejected.setId(8L); rejected.setJobPositionId(6L); rejected.setPublicId("rejected");
        rejected.setClosed(true); rejected.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        rejected.setEvaluationDecision(CandidateEvaluationDecision.NO_HIRE);
        rejected.setEvaluationsInitialized(true); rejected.setClosedAtStageName("Former");
        rejected.setClosedAtStageType("SCREENING"); rejected.setClosedReason("Not suitable");
        rejected.setConsiderForOtherOpenings(true);
        var onboarded = new JobApplication();
        onboarded.setId(9L); onboarded.setJobPositionId(5L); onboarded.setPublicId("onboarded");
        onboarded.setRecruitmentPipelineStage(10L); onboarded.setEvaluationsInitialized(true);
        onboarded.setOnBoardedDateTime(LocalDateTime.now());
        var cancelled = new JobApplication();
        cancelled.setId(10L); cancelled.setJobPositionId(5L); cancelled.setPublicId("cancelled"); cancelled.setEvaluationsInitialized(true);
        cancelled.setClosed(true); cancelled.setApplicationCloseType(JobApplicationCloseType.OFFER_CANCELLED);
        var notJoined = new JobApplication();
        notJoined.setId(13L); notJoined.setJobPositionId(5L); notJoined.setPublicId("not-joined");
        notJoined.setEvaluationsInitialized(true); notJoined.setClosed(true); notJoined.setApplicationCloseType(JobApplicationCloseType.NOT_JOINED);
        var closedOnboarded = new JobApplication();
        closedOnboarded.setId(14L); closedOnboarded.setJobPositionId(5L); closedOnboarded.setPublicId("closed-onboarded");
        closedOnboarded.setEvaluationsInitialized(true); closedOnboarded.setClosed(true); closedOnboarded.setOnboarded(true);
        closedOnboarded.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        var uninitialized = new JobApplication(); uninitialized.setId(11L); uninitialized.setJobPositionId(5L);
        var rejectedBeforeEvaluation = new JobApplication();
        rejectedBeforeEvaluation.setId(12L); rejectedBeforeEvaluation.setJobPositionId(5L);
        rejectedBeforeEvaluation.setPublicId("rejected-before-evaluation");
        rejectedBeforeEvaluation.setClosed(true); rejectedBeforeEvaluation.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        rejectedBeforeEvaluation.setClosedAtStageName("Screening"); rejectedBeforeEvaluation.setClosedAtStageType("SCREENING");
        when(applications.findByJobPositionIdIn(any())).thenReturn(List.of(application, rejected, onboarded, cancelled, notJoined,
                closedOnboarded, uninitialized, rejectedBeforeEvaluation));
        var activeRound = new CandidateEvaluationRound();
        activeRound.setJobApplicationId(7L); activeRound.setOrder(0); activeRound.setName("Interview");
        activeRound.setStatus(CandidateEvaluationStatus.SCHEDULED);
        activeRound.setScheduledAt(java.time.Instant.now().minusSeconds(7200)); activeRound.setDurationMinutes(60);
        activeRound.setLocationType(EvaluationLocationType.ONLINE);
        activeRound.setInterviewers(List.of("first", "second"));
        var rejectedRound = new CandidateEvaluationRound();
        rejectedRound.setJobApplicationId(8L); rejectedRound.setOrder(1); rejectedRound.setName("Final");
        rejectedRound.setStatus(CandidateEvaluationStatus.COMPLETED); rejectedRound.setResult(EvaluationResult.NO_HIRE);
        rejectedRound.setInterviewers(List.of("first", "second"));
        rejectedRound.setScheduledAt(java.time.Instant.parse("2026-01-03T10:00:00Z"));
        rejectedRound.setLocationType(EvaluationLocationType.ONSITE); rejectedRound.setDurationMinutes(90);
        var earlierRound = new CandidateEvaluationRound();
        earlierRound.setJobApplicationId(8L); earlierRound.setOrder(0); earlierRound.setName("Earlier");
        earlierRound.setStatus(CandidateEvaluationStatus.COMPLETED); earlierRound.setResult(EvaluationResult.HIRE);
        when(evaluationRounds.findByJobApplicationIdInOrderByOrderAsc(any())).thenReturn(List.of(activeRound, earlierRound, rejectedRound));
        var interviewer = new User(); interviewer.setPublicId("first"); interviewer.setFirstName("Interview"); interviewer.setLastName("Person");
        when(users.findByTenantIdAndPublicIdIn(eq(2L), any())).thenReturn(List.of(interviewer));

        var result = service.evaluationDirectory();
        assertEquals(6, result.size());
        assertEquals("job-1", result.get(0).getJobId());
        assertEquals("+44 123", result.get(0).getPhone());
        assertEquals("cv.pdf", result.get(0).getResumeName());
        assertEquals("Engineering", result.get(0).getJobDepartment());
        assertEquals(List.of("Interview Person", "second"), result.get(0).getInterviewers());
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, result.get(0).getStatus());
        assertEquals(activeRound.getScheduledAt(), result.get(0).getScheduledAt());
        assertEquals(EvaluationLocationType.ONLINE, result.get(0).getLocationType());
        assertEquals(60, result.get(0).getDurationMinutes());
        assertEquals(CandidateEvaluationStatus.SCHEDULED, activeRound.getStatus());
        assertFalse(result.get(0).isRejected());
        assertTrue(result.get(1).isRejected());
        assertEquals("job-2", result.get(1).getJobId());
        assertEquals("Final", result.get(1).getRoundName());
        assertEquals(List.of("Interview Person", "second"), result.get(1).getInterviewers());
        assertEquals(CandidateEvaluationStatus.COMPLETED, result.get(1).getStatus());
        assertEquals(CandidateEvaluationDecision.NO_HIRE, result.get(1).getDecision());
        assertEquals(rejectedRound.getScheduledAt(), result.get(1).getScheduledAt());
        assertEquals(EvaluationLocationType.ONSITE, result.get(1).getLocationType());
        assertEquals(90, result.get(1).getDurationMinutes());
        assertEquals("Former", result.get(1).getClosedAtStageName());
        assertEquals("SCREENING", result.get(1).getClosedAtStageType());
        assertEquals("Not suitable", result.get(1).getClosedReason());
        assertTrue(result.get(1).getConsiderForOtherOpenings());
        assertFalse(result.get(0).isClosed()); assertFalse(result.get(0).isOnboarded());
        assertTrue(result.get(2).isOnboarded()); assertFalse(result.get(2).isClosed());
        assertTrue(result.get(3).isClosed()); assertFalse(result.get(3).isRejected());
        assertTrue(result.get(4).isClosed()); assertFalse(result.get(4).isRejected());
        assertTrue(result.get(5).isClosed()); assertTrue(result.get(5).isOnboarded());
        verify(evaluationRounds).findByJobApplicationIdInOrderByOrderAsc(argThat(ids -> ids.size() == 6
                && ids.containsAll(List.of(7L, 8L, 9L, 10L, 13L, 14L))));
        verify(evaluationRounds, never()).save(any());
        verify(positions, never()).findAllForTenantAdminAsList(any());
        var json = new ObjectMapper().findAndRegisterModules().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(result.get(0));
        assertEquals("AWAITING_FEEDBACK", json.path("status_name").asText());
        assertEquals("Engineering", json.path("job_department").asText());
        assertFalse(json.path("scheduled_at").isNull());
        assertEquals("ONLINE", json.path("location_type").asText());
        assertEquals(60, json.path("duration_minutes").asInt());
        assertEquals(false, json.path("rejected").asBoolean());
        var closedJson = new ObjectMapper().findAndRegisterModules().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(result.get(1));
        assertTrue(closedJson.path("closed").asBoolean());
        assertEquals("Not suitable", closedJson.path("closed_reason").asText());
        assertEquals("Former", closedJson.path("closed_at_stage_name").asText());
        assertTrue(closedJson.path("consider_for_other_openings").asBoolean());
        var onboardedJson = new ObjectMapper().findAndRegisterModules().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(result.get(5));
        assertTrue(onboardedJson.path("onboarded").asBoolean());
        assertTrue(onboardedJson.path("closed").asBoolean());
    }

    @Test
    void evaluationDirectoryExcludesEarlyRejectionsWithoutQueryingEvaluationRounds() {
        var job = new JobPosition(); job.setId(5L); job.setPublicId("job"); job.setStatus(JobStatus.OPEN);
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of(job));
        application.setId(7L); application.setJobPositionId(5L);
        application.setClosed(true); application.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        when(applications.findByJobPositionIdIn(any())).thenReturn(List.of(application));

        assertTrue(service.evaluationDirectory().isEmpty());
        verifyNoInteractions(evaluationRounds);
    }

    @Test
    void evaluationDirectoryAvoidsFurtherQueriesWhenNoJobsOrEvaluationsAreAccessible() {
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of());
        assertTrue(service.evaluationDirectory().isEmpty());
        verifyNoInteractions(departments, evaluationRounds);
        verify(applications, never()).findByJobPositionIdIn(any());
        var job = new JobPosition(); job.setId(5L);
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of(job));
        when(applications.findByJobPositionIdIn(any())).thenReturn(List.of(application));
        assertTrue(service.evaluationDirectory().isEmpty());
        verifyNoInteractions(departments, evaluationRounds);
    }

    @Test
    void candidateDirectoryForAdminUsesTenantScopedJobs() {
        when(access.isUserInJobPositionAdminRole(any())).thenReturn(true);
        when(positions.findAllForTenantAdminAsList(2L)).thenReturn(List.of());
        assertTrue(service.candidates().isEmpty());
        verify(positions, never()).findAllForTenantNonAdminAsList(any(), any(), any());
    }

    @Test
    void candidateDirectoryRejectsAnOpenApplicationWithAnotherJobsStage() {
        JobPosition job = new JobPosition();
        job.setId(5L);
        when(positions.findAllForTenantNonAdminAsList(2L, 1L, "user")).thenReturn(List.of(job));
        var stage = stage(10L, "a");
        stage.setJobPositionId(6L);
        when(stages.findByJobPositionIdIn(any())).thenReturn(List.of(stage));
        application.setJobPositionId(5L);
        when(applications.findByJobPositionIdIn(any())).thenReturn(List.of(application));
        assertThrows(InternalServerException.class, () -> service.candidates());
    }

    @Test
    void movesOnlyToImmediateNextStage() {
        LocalDateTime before = LocalDateTime.now();
        service.move("job", "candidate", new MoveCandidateReq("a", "b"));
        assertEquals(11L, application.getRecruitmentPipelineStage());
        assertFalse(application.isOnboarded());
        assertFalse(application.isConcluded());
        assertNotNull(application.getStageEnteredAt());
        assertFalse(application.getStageEnteredAt().isBefore(before));
        verify(applications).save(application);
        verify(access).assertReadAccess(any(), any());
    }

    @Test
    void boardOrdersByStageEntryTimeWithCreationFallback() {
        application.setPublicId("moved");
        application.setCreatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        application.setStageEnteredAt(LocalDateTime.of(2026, 3, 1, 0, 0));
        JobApplication newerApplication = new JobApplication();
        newerApplication.setPublicId("newer");
        newerApplication.setRecruitmentPipelineStage(10L);
        newerApplication.setCreatedAt(LocalDateTime.of(2026, 2, 1, 0, 0));
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(newerApplication, application));

        assertEquals(List.of("moved", "newer"), service.board("job").getStages().get(0).getCandidates().stream()
                .map(candidate -> candidate.getId()).toList());
    }

    @Test
    void movingToOnboardedRecordsTheTransitionTime() {
        var from = stage(10L, "a");
        var onboarded = stage(11L, "b");
        onboarded.setRoundType(RecruitmentPipelineRoundType.ONBOARDED);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(from, onboarded));
        LocalDateTime before = LocalDateTime.now();

        service.move("job", "candidate", new MoveCandidateReq("a", "b"));

        assertNotNull(application.getOnBoardedDateTime());
        assertFalse(application.getOnBoardedDateTime().isBefore(before));
        assertFalse(application.getOnBoardedDateTime().isAfter(LocalDateTime.now()));
        assertTrue(application.isOnboarded());
        assertTrue(application.isConcluded());
        verify(applications).save(application);
    }

    @Test
    void concludedReflectsEitherClosureOrOnboarding() {
        assertFalse(application.isOnboarded());
        assertFalse(application.isConcluded());
        application.setClosed(true);
        assertTrue(application.isConcluded());
        application.setClosed(false);
        assertFalse(application.isConcluded());
        application.setOnBoardedDateTime(LocalDateTime.now());
        assertTrue(application.isOnboarded());
        assertTrue(application.isConcluded());
        application.setClosed(true);
        assertTrue(application.isConcluded());
        application.setClosed(false);
        application.setOnBoardedDateTime(null);
        assertTrue(application.isConcluded());
    }

    @Test
    void migrationBackfillsExistingOnboardedApplicationsAndDefaultsNewOnesToFalse() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:onboarded_migration;MODE=MySQL")) {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE job_application (id BIGINT PRIMARY KEY, job_position_id BIGINT, recruitment_pipeline_stage BIGINT, on_boarded_date_time TIMESTAMP)");
                statement.execute("CREATE TABLE job_recruitment_pipeline_round (id BIGINT PRIMARY KEY, job_position BIGINT, round_type VARCHAR(30))");
                statement.execute("INSERT INTO job_recruitment_pipeline_round VALUES (1, 10, 'ONBOARDED'), (2, 10, 'HIRED')");
                statement.execute("INSERT INTO job_application VALUES (1, 10, 2, TIMESTAMP '2026-01-01 10:00:00'), (2, 10, 1, NULL), (3, 10, 2, NULL), (4, 20, 1, NULL)");
            }
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("sql/sprint_53.sql"));
            try (var statement = connection.createStatement()) {
                statement.execute("INSERT INTO job_application (id, job_position_id) VALUES (5, 10)");
                try (var rows = statement.executeQuery("SELECT is_onboarded FROM job_application ORDER BY id")) {
                    for (boolean expected : new boolean[] {true, true, false, false, false}) {
                        assertTrue(rows.next());
                        assertEquals(expected, rows.getBoolean(1));
                        assertFalse(rows.wasNull());
                    }
                    assertFalse(rows.next());
                }
            }
        }
    }

    @Test
    void rejectsSkippingBackwardAndStaleMoves() {
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "c")));
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("b", "a")));
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("b", "c")));
        assertEquals(10L, application.getRecruitmentPipelineStage());
        verify(applications, never()).save(any());
    }

    @Test
    void initializesEvaluationsWhenMovingIntoConfiguredEvaluationStage() {
        var a = stage(10L, "a");
        var evaluating = stage(11L, "evaluating");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(a, evaluating));
        application.setEvaluationPlanVersion(1);
        var oldRound = new com.deepconnect.ats.job.model.JobEvaluationPlanRound();
        oldRound.setActive(false);
        var plan = List.of(oldRound);
        var currentRound = new com.deepconnect.ats.job.model.JobEvaluationPlanRound();
        currentRound.setPlanVersion(2);
        positions.findForUpdate("job", 2L).orElseThrow().setEvaluationPlanRounds(List.of(currentRound));
        when(evaluationPlans.findByJobPositionIdAndPlanVersionOrderByOrderAsc(5L, 1)).thenReturn(plan);
        service.move("job", "candidate", new MoveCandidateReq("a", "evaluating"));
        verify(evaluations).initializeLocked(application, plan);
        assertEquals(11L, application.getRecruitmentPipelineStage());
    }

    @Test
    void rejectsMovingIntoEvaluationsWhenApplicationVersionIsUnknown() {
        var a = stage(10L, "a");
        var evaluating = stage(11L, "evaluating");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(a, evaluating));

        assertThrows(InternalServerException.class,
                () -> service.move("job", "candidate", new MoveCandidateReq("a", "evaluating")));
        verify(evaluations, never()).initializeLocked(any(), any());
        assertEquals(10L, application.getRecruitmentPipelineStage());
    }

    @Test
    void leavingEvaluationsRequiresCompletedRoundsAndOverallPass() {
        var evaluating = stage(10L, "a");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        var next = stage(11L, "b");
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(evaluating, next));
        application.setId(7L);
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "b")));
        application.setEvaluationsInitialized(true);
        application.setEvaluationDecision(CandidateEvaluationDecision.NO_HIRE);
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "b")));
        application.setEvaluationDecision(CandidateEvaluationDecision.HIRE);
        var round = new CandidateEvaluationRound();
        round.setJobApplicationId(7L);
        round.setOrder(0);
        when(evaluationRounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round));
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "b")));
        assertEquals(10L, application.getRecruitmentPipelineStage());
        round.setStatus(CandidateEvaluationStatus.COMPLETED);
        round.setResult(EvaluationResult.STRONG_HIRE);
        service.move("job", "candidate", new MoveCandidateReq("a", "b"));
        assertEquals(11L, application.getRecruitmentPipelineStage());
    }

    @Test
    void rejectionFromEvaluationsAllowsEitherCompletedHiringDecision() {
        var evaluating = stage(10L, "a");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(evaluating));
        application.setId(7L);
        application.setEvaluationDecision(CandidateEvaluationDecision.HIRE);
        var error = assertThrows(CustomException.class, () -> service.reject("job", "candidate", new RejectCandidateReq("a", null, false)));
        assertEquals("exception.jobEvaluationDecisionRequired", error.getMessageKey());
        application.setEvaluationsInitialized(true);
        application.setEvaluationDecision(null);
        assertThrows(CustomException.class, () -> service.reject("job", "candidate", new RejectCandidateReq("a", null, false)));

        var round = new CandidateEvaluationRound();
        round.setJobApplicationId(7L); round.setOrder(0);
        when(evaluationRounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round));
        for (var decision : CandidateEvaluationDecision.values()) {
            application.setClosed(false);
            application.setEvaluationDecision(decision);
            round.setStatus(CandidateEvaluationStatus.PENDING); round.setResult(null);
            assertThrows(CustomException.class, () -> service.reject("job", "candidate", new RejectCandidateReq("a", null, false)));
            assertFalse(application.isClosed());
            round.setStatus(CandidateEvaluationStatus.COMPLETED); round.setResult(EvaluationResult.HIRE);
            service.reject("job", "candidate", new RejectCandidateReq("a", null, false));
            assertTrue(application.isClosed());
                assertEquals(1L, application.getClosedByUserId());
                assertEquals("user", application.getClosedByUserPublicId());
            assertEquals(JobApplicationCloseType.REJECTED, application.getApplicationCloseType());
            assertEquals(decision, application.getEvaluationDecision());
        }
    }

    @Test
    void showsEvaluationProgressAndResultCountsOnTheBoard() {
        JobPosition job = new JobPosition();
        job.setId(5L);
        job.setPublicId("job");
        job.setTenantId(2L);
        job.setOwnerId(20L);
        var owner = new User();
        owner.setTenantId(2L);
        owner.setFirstName("Job");
        owner.setLastName("Owner");
        when(users.findById(20L)).thenReturn(Optional.of(owner));
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        var stage = stage(10L, "a");
        stage.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(stage));
        application.setId(7L);
        application.setEvaluationsInitialized(true);
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(application));
        var first = new CandidateEvaluationRound();
        first.setJobApplicationId(7L);
        first.setOrder(0);
        first.setName("First");
        first.setStatus(CandidateEvaluationStatus.COMPLETED);
        first.setResult(EvaluationResult.STRONG_HIRE);
        var last = new CandidateEvaluationRound();
        last.setJobApplicationId(7L);
        last.setOrder(1);
        last.setName("Final");
        last.setStatus(CandidateEvaluationStatus.SCHEDULED);
        last.setInterviewers(List.of("interviewer"));
        var interviewer = new User();
        interviewer.setPublicId("interviewer");
        interviewer.setFirstName("Interview");
        interviewer.setLastName("Person");
        when(users.findByTenantIdAndPublicIdIn(2L, java.util.Set.of("interviewer"))).thenReturn(List.of(interviewer));
        when(evaluationRounds.findByJobApplicationIdInOrderByOrderAsc(List.of(7L))).thenReturn(List.of(last, first));
        var summary = service.board("job").getStages().get(0).getCandidates().get(0).getEvaluation();
        assertEquals("Final", summary.currentRoundName());
        assertEquals(CandidateEvaluationStatus.SCHEDULED, summary.currentStatus());
        assertEquals(1, summary.completedRounds());
        assertEquals(2, summary.totalRounds());
        assertEquals(1, summary.strongYes());
        assertEquals(List.of("Interview Person"), summary.currentOwners());
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(service.board("job")).path("stages").get(0).path("candidates").get(0).path("evaluation");
        assertEquals("Final", json.path("current_round_name").asText());
        assertEquals(1, json.path("current_status").asInt());
        assertEquals("SCHEDULED", json.path("current_status_name").asText());
        assertEquals(1, json.path("completed_rounds").asInt());
        assertEquals(2, json.path("total_rounds").asInt());
        assertEquals("Interview Person", json.path("current_owners").get(0).asText());
        assertEquals(1, json.path("strong_yes").asInt());
        assertEquals(2, json.path("round_results").size());
        assertEquals("First", json.path("round_results").get(0).path("name").asText());
        assertEquals(0, json.path("round_results").get(0).path("result").asInt());
        assertEquals("STRONG_HIRE", json.path("round_results").get(0).path("result_name").asText());
        assertEquals("Final", json.path("round_results").get(1).path("name").asText());
        assertTrue(json.path("round_results").get(1).path("result").isNull());
        assertTrue(json.path("round_results").get(1).path("result_name").isNull());
        last.setScheduledAt(java.time.Instant.now().minusSeconds(3600));
        last.setDurationMinutes(60);
        summary = service.board("job").getStages().get(0).getCandidates().get(0).getEvaluation();
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, summary.currentStatus());
        verify(evaluationRounds).save(last);
        last.setStatus(CandidateEvaluationStatus.PENDING);
        summary = service.board("job").getStages().get(0).getCandidates().get(0).getEvaluation();
        assertEquals(List.of("Job Owner"), summary.currentOwners());
        last.setStatus(CandidateEvaluationStatus.COMPLETED);
        last.setResult(EvaluationResult.STRONG_NO_HIRE);
        summary = service.board("job").getStages().get(0).getCandidates().get(0).getEvaluation();
        assertEquals("Final", summary.currentRoundName());
        assertEquals(CandidateEvaluationStatus.COMPLETED, summary.currentStatus());
        assertEquals("COMPLETED", summary.currentStatusName());
        assertEquals(1, summary.strongNo());
        assertTrue(summary.currentOwners().isEmpty());
        assertEquals(EvaluationResult.STRONG_NO_HIRE, summary.roundResults().get(1).result());
        application.setEvaluationsCompleted(true);
        application.setEvaluationDecisionPending(true);
        application.setEvaluationDecisionPendingOnUserId(22L);
        application.setEvaluationDecisionPendingOnUserName("Old Name");
        var manager = new User();
        manager.setId(22L);
        manager.setTenantId(2L);
        manager.setFirstName("Current");
        manager.setLastName("Manager");
        when(users.findByIdIn(Set.of(22L))).thenReturn(List.of(manager));
        var pendingBoard = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(service.board("job"));
        var pendingSummary = pendingBoard.path("stages").get(0).path("candidates").get(0).path("evaluation");
        assertTrue(pendingSummary.path("evaluations_completed").asBoolean());
        assertTrue(pendingSummary.path("evaluation_decision_pending").asBoolean());
        assertEquals("Current Manager", pendingSummary.path("evaluation_decision_pending_on_user_name").asText());
        assertTrue(pendingBoard.path("evaluations").get(0).path("evaluations_completed").asBoolean());
        assertTrue(pendingBoard.path("evaluations").get(0).path("evaluation_decision_pending").asBoolean());
        assertFalse(pendingBoard.toString().contains("candidate_user_id"));
        last.setResult(null);
        last.setStatus(CandidateEvaluationStatus.CANCELLED);
        var cancelled = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(service.board("job")).path("stages").get(0).path("candidates").get(0).path("evaluation");
        assertEquals(6, cancelled.path("current_status").asInt());
        assertEquals("CANCELLED", cancelled.path("current_status_name").asText());
        assertEquals(2, cancelled.path("completed_rounds").asInt());
        assertEquals(1, cancelled.path("cancelled").asInt());
        assertEquals(6, cancelled.path("round_results").get(1).path("status").asInt());
        assertTrue(cancelled.path("round_results").get(1).path("result").isNull());
    }

    @Test
    void evaluationListIncludesActiveAdvancedAndRejectedCandidatesWithDisplayedRoundInterviewers() {
        JobPosition job = positions.findForUpdate("job", 2L).orElseThrow();
        job.setTenantId(2L);
        job.setOwnerId(20L);
        var owner = new User();
        owner.setTenantId(2L);
        owner.setFirstName("Job");
        owner.setLastName("Owner");
        when(users.findById(20L)).thenReturn(Optional.of(owner));
        var evaluating = stage(10L, "evaluating");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        var hired = stage(11L, "hired");
        hired.setRoundType(RecruitmentPipelineRoundType.HIRED);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(evaluating, hired));

        application.setId(7L);
        application.setPublicId("active");
        application.setEvaluationsInitialized(true);
        var advanced = new JobApplication();
        advanced.setId(8L);
        advanced.setPublicId("advanced");
        advanced.setRecruitmentPipelineStage(11L);
        advanced.setEvaluationsInitialized(true);
        advanced.setEvaluationDecision(CandidateEvaluationDecision.HIRE);
        var rejected = new JobApplication();
        rejected.setId(9L);
        rejected.setPublicId("rejected");
        rejected.setClosed(true);
        rejected.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        rejected.setConsiderForOtherOpenings(false);
        rejected.setClosedAtStageName("Former evaluation");
        rejected.setClosedAtStageType("EVALUATING");
        rejected.setClosedReason("Timing");
        rejected.setEvaluationsInitialized(true);
        rejected.setEvaluationDecision(CandidateEvaluationDecision.NO_HIRE);
        var noEvaluation = new JobApplication();
        noEvaluation.setId(10L);
        noEvaluation.setRecruitmentPipelineStage(10L);
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(application, advanced, rejected, noEvaluation));

        var oldRound = new CandidateEvaluationRound();
        oldRound.setJobApplicationId(7L);
        oldRound.setName("Previous round");
        oldRound.setOrder(0);
        oldRound.setStatus(CandidateEvaluationStatus.COMPLETED);
        oldRound.setResult(EvaluationResult.HIRE);
        oldRound.setInterviewers(List.of("old"));
        var current = new CandidateEvaluationRound();
        current.setJobApplicationId(7L);
        current.setName("Current round");
        current.setOrder(1);
        current.setInterviewers(List.of("first", "second"));
        current.setScheduledAt(java.time.Instant.parse("2026-01-01T10:00:00Z"));
        current.setDurationMinutes(60);
        current.setLocationType(EvaluationLocationType.ONLINE);
        var earlierFinished = new CandidateEvaluationRound();
        earlierFinished.setJobApplicationId(8L);
        earlierFinished.setName("Earlier round");
        earlierFinished.setOrder(0);
        earlierFinished.setStatus(CandidateEvaluationStatus.COMPLETED);
        earlierFinished.setResult(EvaluationResult.HIRE);
        var finished = new CandidateEvaluationRound();
        finished.setJobApplicationId(8L);
        finished.setName("Final round");
        finished.setOrder(1);
        finished.setStatus(CandidateEvaluationStatus.COMPLETED);
        finished.setResult(EvaluationResult.HIRE);
        finished.setInterviewers(List.of("second"));
        finished.setScheduledAt(java.time.Instant.parse("2026-02-01T10:00:00Z"));
        finished.setDurationMinutes(120);
        finished.setLocationType(EvaluationLocationType.ONSITE);
        var cancelled = new CandidateEvaluationRound();
        cancelled.setJobApplicationId(9L);
        cancelled.setName("Cancelled round");
        cancelled.setOrder(0);
        cancelled.setStatus(CandidateEvaluationStatus.CANCELLED);
        cancelled.setScheduledAt(java.time.Instant.parse("2026-03-01T10:00:00Z"));
        cancelled.setDurationMinutes(30);
        cancelled.setLocationType(EvaluationLocationType.ONLINE);
        when(evaluationRounds.findByJobApplicationIdInOrderByOrderAsc(List.of(7L, 8L, 9L)))
                .thenReturn(List.of(current, oldRound, finished, earlierFinished, cancelled));
        var first = new User();
        first.setPublicId("first");
        first.setFirstName("First");
        first.setLastName("Interviewer");
        var second = new User();
        second.setPublicId("second");
        second.setFirstName("Second");
        second.setLastName("Interviewer");
        when(users.findByTenantIdAndPublicIdIn(eq(2L), any())).thenReturn(List.of(first, second));

        var result = service.board("job");
        assertEquals(3, result.getEvaluations().size());
        var activeEvaluation = result.getEvaluations().get(0);
        assertEquals("active", activeEvaluation.getId());
        assertEquals("Current round", activeEvaluation.getRoundName());
        assertEquals("EVALUATING", activeEvaluation.getStageType());
        assertEquals(CandidateEvaluationStatus.PENDING, activeEvaluation.getStatus());
        assertEquals(List.of("First Interviewer", "Second Interviewer"), activeEvaluation.getInterviewers());
        assertNull(activeEvaluation.getDecision());
        assertNull(activeEvaluation.getScheduledAt());
        assertNull(activeEvaluation.getDurationMinutes());
        assertNull(activeEvaluation.getLocationType());
        assertEquals(List.of("Job Owner"), result.getStages().get(0).getCandidates().get(0).getEvaluation().currentOwners());
        assertEquals("HIRED", result.getEvaluations().get(1).getStageType());
        assertEquals(CandidateEvaluationDecision.HIRE, result.getStages().get(1).getCandidates().get(0).getEvaluation().decision());
        assertEquals("Final round", result.getEvaluations().get(1).getRoundName());
        assertEquals(CandidateEvaluationDecision.HIRE, result.getEvaluations().get(1).getDecision());
        assertEquals(List.of("Second Interviewer"), result.getEvaluations().get(1).getInterviewers());
        assertEquals(finished.getScheduledAt(), result.getEvaluations().get(1).getScheduledAt());
        assertEquals(120, result.getEvaluations().get(1).getDurationMinutes());
        assertEquals(EvaluationLocationType.ONSITE, result.getEvaluations().get(1).getLocationType());
        assertEquals("Former evaluation", result.getEvaluations().get(2).getStageName());
        assertEquals("Cancelled round", result.getEvaluations().get(2).getRoundName());
        assertEquals("EVALUATING", result.getEvaluations().get(2).getStageType());
        assertEquals(CandidateEvaluationStatus.CANCELLED, result.getEvaluations().get(2).getStatus());
        assertEquals(CandidateEvaluationDecision.NO_HIRE, result.getEvaluations().get(2).getDecision());
        assertEquals("Former evaluation", result.getEvaluations().get(2).getClosedAtStageName());
        assertEquals("EVALUATING", result.getEvaluations().get(2).getClosedAtStageType());
        assertEquals("Timing", result.getEvaluations().get(2).getClosedReason());
        assertFalse(result.getEvaluations().get(2).getConsiderForOtherOpenings());
        assertTrue(result.getEvaluations().get(2).getInterviewers().isEmpty());
        assertNull(result.getEvaluations().get(2).getScheduledAt());
        assertNull(result.getEvaluations().get(2).getDurationMinutes());
        assertNull(result.getEvaluations().get(2).getLocationType());
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(result);
        assertEquals(0, json.path("evaluations").get(0).path("status").asInt());
        assertEquals("Current round", json.path("evaluations").get(0).path("round_name").asText());
        assertEquals("PENDING", json.path("evaluations").get(0).path("status_name").asText());
        assertEquals(1, json.path("evaluations").get(2).path("decision").asInt());
        verify(access).assertReadAccess(any(), eq(job));
        verify(users).findByTenantIdAndPublicIdIn(eq(2L), any());
    }

    @Test
    void recordsRejectionAndPreventsFurtherMoves() {
        service.reject("job", "candidate", new RejectCandidateReq("a", "  Not a fit  ", true));
        assertTrue(application.isClosed());
        assertEquals(JobApplicationCloseType.REJECTED, application.getApplicationCloseType());
        assertEquals("Not a fit", application.getClosedReason());
        assertEquals(Boolean.TRUE, application.getConsiderForOtherOpenings());
        assertEquals(10L, application.getRecruitmentPipelineStage());
        assertEquals("Stage a", application.getClosedAtStageName());
        assertEquals("APPLIED", application.getClosedAtStageType());
        assertNotNull(application.getClosedAt());
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "b")));
        assertThrows(CustomException.class, () -> service.reject("job", "candidate", new RejectCandidateReq("a", null, false)));
        verify(applications, times(1)).save(application);
    }

    @Test
    void rejectsStaleRejectionWithoutModifyingApplication() {
        assertThrows(CustomException.class, () -> service.reject("job", "candidate", new RejectCandidateReq("b", null, false)));
        assertFalse(application.isClosed());
        verify(applications, never()).save(any());
    }

    private List<JobRecruitmentPipelineRound> closureStages() {
        var applied = stage(10L, "applied");
        var evaluating = stage(11L, "evaluating");
        evaluating.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        var customOffer = stage(12L, "custom-offer");
        customOffer.setRoundType(RecruitmentPipelineRoundType.CUSTOM);
        var offered = stage(13L, "offered");
        offered.setRoundType(RecruitmentPipelineRoundType.OFFERED);
        var hired = stage(14L, "hired");
        hired.setRoundType(RecruitmentPipelineRoundType.HIRED);
        var customHired = stage(15L, "custom-hired");
        customHired.setRoundType(RecruitmentPipelineRoundType.CUSTOM);
        var onboarded = stage(16L, "onboarded");
        onboarded.setRoundType(RecruitmentPipelineRoundType.ONBOARDED);
        var after = stage(17L, "after");
        after.setRoundType(RecruitmentPipelineRoundType.CUSTOM);
        return List.of(applied, evaluating, customOffer, offered, hired, customHired, onboarded, after);
    }

    @Test
    void closesOffersAndNonJoiningCandidatesWithRejectionDetails() {
        var rounds = closureStages();
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(rounds);
        for (int i = 2; i <= 5; i++) {
            var stage = rounds.get(i);
            application.setClosed(false);
            application.setRecruitmentPipelineStage(stage.getId());
            var request = new RejectCandidateReq(stage.getPublicId(), i == 5 ? "  " : "  candidate reason  ", false);
            if (i < 4) service.cancelOffer("job", "candidate", request);
            else service.notJoining("job", "candidate", request);
            assertTrue(application.isClosed());
            assertEquals(1L, application.getClosedByUserId());
            assertEquals("user", application.getClosedByUserPublicId());
            assertEquals(i < 4 ? JobApplicationCloseType.OFFER_CANCELLED : JobApplicationCloseType.NOT_JOINED,
                    application.getApplicationCloseType());
            assertEquals(i == 5 ? null : "candidate reason", application.getClosedReason());
            assertEquals(Boolean.FALSE, application.getConsiderForOtherOpenings());
            assertNotNull(application.getClosedAt());
            assertEquals(stage.getName(), application.getClosedAtStageName());
            assertEquals(stage.getRoundType().name(), application.getClosedAtStageType());
            assertEquals(stage.getId(), application.getRecruitmentPipelineStage());
            assertThrows(CustomException.class, () -> service.notJoining("job", "candidate", request));
        }
        verify(access, times(8)).assertReadAccess(any(), any());
        verify(applications, times(4)).save(application);
    }

    @Test
    void rejectsClosureOutsideOrderedBoundariesOrAtStaleStage() {
        var rounds = closureStages();
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(rounds);
        for (int i = 0; i < rounds.size(); i++) {
            var stage = rounds.get(i);
            application.setRecruitmentPipelineStage(stage.getId());
            var request = new RejectCandidateReq(stage.getPublicId(), null, true);
            if (i < 2 || i >= 4)
                assertThrows(CustomException.class, () -> service.cancelOffer("job", "candidate", request));
            if (i < 4 || i >= 6)
                assertThrows(CustomException.class, () -> service.notJoining("job", "candidate", request));
        }
        application.setRecruitmentPipelineStage(rounds.get(2).getId());
        assertThrows(CustomException.class, () -> service.cancelOffer("job", "candidate",
                new RejectCandidateReq("offered", null, true)));
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(rounds.get(2)));
        assertThrows(CustomException.class, () -> service.cancelOffer("job", "candidate",
                new RejectCandidateReq("custom-offer", null, true)));
        assertFalse(application.isClosed());
        verify(applications, never()).save(any());
    }

    @Test
    void showsRejectedCandidatesSeparatelyAndCountsOnlyActivePipelineCandidates() {
        JobPosition job = new JobPosition();
        job.setId(5L);
        job.setPublicId("job");
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        JobApplication rejected = new JobApplication();
        rejected.setClosed(true);
        rejected.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        rejected.setConsiderForOtherOpenings(false);
        rejected.setClosedReason("Experience");
        rejected.setClosedAtStageName("Original stage");
        rejected.setClosedAtStageType("SCREENING");
        rejected.setClosedAt(LocalDateTime.of(2026, 11, 20, 12, 0));
        rejected.setRecruitmentPipelineStage(null);
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(application, rejected));
        var result = service.board("job");
        assertEquals(2, result.getTotalApplications());
        assertEquals(1, result.getPipelineCount());
        assertEquals(1, result.getStages().get(0).getCandidates().size());
        assertEquals(1, result.getRejectedCandidates().size());
        assertEquals("Experience", result.getRejectedCandidates().get(0).getClosedReason());
        assertEquals(Boolean.FALSE, result.getRejectedCandidates().get(0).getConsiderForOtherOpenings());
        assertEquals("Original stage", result.getRejectedCandidates().get(0).getClosedAtStageName());
        assertEquals("SCREENING", result.getRejectedCandidates().get(0).getClosedAtStageType());
        assertEquals(rejected.getClosedAt(), result.getRejectedCandidates().get(0).getClosedAt());
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(result).path("rejected_candidates").get(0);
        assertTrue(json.path("closed").asBoolean());
        assertEquals(0, json.path("application_close_type").asInt());
        assertEquals("Experience", json.path("closed_reason").asText());
        assertEquals("Original stage", json.path("closed_at_stage_name").asText());
        assertEquals("SCREENING", json.path("closed_at_stage_type").asText());
        assertTrue(json.hasNonNull("closed_at"));
        assertFalse(json.has("rejection_reason"));
    }

    @Test
    void doesNotMisclassifyOtherClosureTypesAsRejections() {
        JobPosition job = new JobPosition();
        job.setId(5L);
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        application.setClosed(true);
        application.setId(7L);
        application.setEvaluationsInitialized(true);
        application.setApplicationCloseType(JobApplicationCloseType.OFFER_CANCELLED);
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(application));
        var result = service.board("job");
        assertTrue(result.getRejectedCandidates().isEmpty());
        assertEquals(1, result.getOfferCancelledCandidates().size());
        assertTrue(result.getNotJoinedCandidates().isEmpty());
        assertEquals(1, result.getEvaluations().size());
        assertNull(result.getEvaluations().get(0).getRoundName());
        application.setApplicationCloseType(JobApplicationCloseType.NOT_JOINED);
        result = service.board("job");
        assertTrue(result.getRejectedCandidates().isEmpty());
        assertTrue(result.getOfferCancelledCandidates().isEmpty());
        assertEquals(1, result.getNotJoinedCandidates().size());
        assertEquals(1, result.getEvaluations().size());
        application.setApplicationCloseType(null);
        assertThrows(InternalServerException.class, () -> service.board("job"));
        assertThrows(CustomException.class, () -> service.move("job", "candidate", new MoveCandidateReq("a", "b")));
    }

    @Test
    void rejectsInaccessibleJobBeforeReadingCandidates() {
        when(positions.findForUpdate("other", 2L)).thenReturn(Optional.empty());
        assertThrows(InternalServerException.class, () -> service.move("other", "candidate", new MoveCandidateReq("a", "b")));
        verifyNoInteractions(applications);
    }

    @Test
    void includesApplicationCreationTimeOnBoard() throws Exception {
        JobPosition job = new JobPosition();
        job.setId(5L);
        job.setPublicId("job");
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        when(applications.findByJobPositionIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(application));
        LocalDateTime createdAt = LocalDateTime.of(2026, 11, 18, 12, 0);
        application.setCreatedAt(createdAt);
        var result = service.board("job");
        assertEquals(createdAt, result.getStages().get(0).getCandidates().get(0).getCreatedAt());
        var mapper = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        assertEquals("2026-11-18T12:00:00", mapper.readTree(mapper.writeValueAsString(result))
                .path("stages").get(0).path("candidates").get(0).path("created_at").asText());
        assertEquals("APPLIED", mapper.readTree(mapper.writeValueAsString(result))
                .path("stages").get(0).path("stage_type").asText());
    }

    @Test
    void distinguishesOptionalStageTypes() {
        JobPosition job = new JobPosition();
        job.setId(5L);
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        var approval = stage(10L, "approval");
        var background = stage(11L, "background");
        var custom = stage(12L, "custom");
        approval.setRoundType(RecruitmentPipelineRoundType.OFFER_APPROVAL);
        background.setRoundType(RecruitmentPipelineRoundType.BACKGROUND_CHECK);
        custom.setRoundType(RecruitmentPipelineRoundType.CUSTOM);
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(approval, background, custom));
        var result = service.board("job");
        assertEquals(List.of("OFFER_APPROVAL", "BACKGROUND_CHECK", "CUSTOM"),
                result.getStages().stream().map(stage -> stage.getStageType()).toList());
    }
}
