package com.deepconnect.ats.candidatepipeline;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationResult;
import com.deepconnect.ats.candidatepipeline.enums.EvaluationLocationType;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationFeedback;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationFeedbackRepository;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.candidatepipeline.service.CandidateEvaluationService;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.evaluationplan.enums.EvaluationPlanRoundType;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobRecruitmentPipelineRound;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.service.JobPositionAccessService;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

class CandidateEvaluationServiceTest {
    private final JobPositionRepository positions = mock(JobPositionRepository.class);
    private final JobRecruitmentPipelineRoundRepository stages = mock(JobRecruitmentPipelineRoundRepository.class);
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final CandidateEvaluationRoundRepository rounds = mock(CandidateEvaluationRoundRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CandidateEvaluationFeedbackRepository feedbacks = mock(CandidateEvaluationFeedbackRepository.class);
    private final CandidateEvaluationService service = new CandidateEvaluationService(positions, stages, applications,
            rounds, new JobPositionAccessService(), users, feedbacks);
    private final JobPosition job = new JobPosition();
    private final JobApplication application = new JobApplication();
    private final CandidateEvaluationRound round = new CandidateEvaluationRound();
    private final JobRecruitmentPipelineRound stage = new JobRecruitmentPipelineRound();

    @BeforeEach
    void setUp() {
        login(1L, "recruiter", false);
        job.setId(5L);
        job.setTenantId(2L);
        job.setOwnerId(9L);
        job.setRecruiters(List.of("recruiter", "outsider", "first", "second"));
        job.setHiringManagers(List.of("manager"));
        User manager = new User();
        manager.setId(2L);
        manager.setPublicId("manager");
        manager.setTenantId(2L);
        manager.setFirstName("Hiring");
        manager.setLastName("Manager");
        when(users.findByPublicIdAndDeactivatedFalseAndLockedFalse("manager")).thenReturn(Optional.of(manager));
        application.setId(7L);
        application.setJobPositionId(5L);
        application.setRecruitmentPipelineStage(10L);
        application.setEvaluationsInitialized(true);
        stage.setId(10L);
        stage.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        round.setJobApplicationId(7L);
        round.setPublicId("round");
        round.setOrder(0);
        when(applications.findJobPublicIdForCandidate("candidate", 2L)).thenReturn(Optional.of("job"));
        when(positions.findForUpdate("job", 2L)).thenReturn(Optional.of(job));
        when(positions.findByPublicIdAndTenantIdAndDeactivatedFalse("job", 2L)).thenReturn(Optional.of(job));
        when(applications.findByPublicIdAndJobPositionId("candidate", 5L)).thenReturn(Optional.of(application));
        when(stages.findByJobPositionIdOrderByOrderAsc(5L)).thenReturn(List.of(stage));
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round));
    }

    private void login(long userId, String publicId, boolean admin) {
        var authorities = admin ? List.of(new SimpleGrantedAuthority(PermissionType.JOB_POSITION_ADMIN.getCode())) : List.<SimpleGrantedAuthority>of();
        var user = new LoggedInUserDetails(2L, userId, publicId, "user@example.com", "user name", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void interviewerAccessIsCandidateScopedAndCannotManage() {
        var authorities = List.of(new SimpleGrantedAuthority("itvs"));
        var user = new LoggedInUserDetails(2L, 1L, "first", "user@example.com", "user", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
        round.setId(11L);
        round.setInterviewers(List.of("first", "second"));
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        var submitted = new CandidateEvaluationFeedback();
        submitted.setInterviewerId("second"); submitted.setCandidateEvaluationRoundId(11L); submitted.setSubmitted(true);
        when(rounds.findByPublicIdAndJobApplicationId("round", 7L)).thenReturn(Optional.of(round));
        when(feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(11L, "second")).thenReturn(Optional.of(submitted));
        assertTrue(service.getSubmittedFeedback("candidate", "round", "second").submitted());
        submitted.setSubmitted(false);
        assertThrows(CustomException.class, () -> service.getSubmittedFeedback("candidate", "round", "second"));
        submitted.setSubmitted(true);
        var response = service.get("candidate");
        assertFalse(response.canManage());
        assertTrue(response.rounds().get(0).canEnterFeedback());
        service.saveFeedback("candidate", "round",
                new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(null, "draft", null, null), false);
        assertThrows(CustomException.class, () -> service.getFeedback("candidate", "wrong-round"));
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "wrong-round",
                new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(null, null, null, null), false));
        assertThrows(InternalServerException.class, () -> service.schedule("candidate", "round", Instant.now(), 30, EvaluationLocationType.ONLINE, null));
        application.setClosed(true);
        assertTrue(service.getSubmittedFeedback("candidate", "round", "second").submitted());
        assertThrows(CustomException.class, () -> service.getFeedback("candidate", "round"));
        round.setInterviewers(List.of("second"));
        assertThrows(CustomException.class, () -> service.get("candidate"));
        assertThrows(CustomException.class, () -> service.getSubmittedFeedback("candidate", "round", "second"));
    }

    @Test
    void dualPermissionUserCanReadAssignedCandidateWithoutJobAccessButCannotManage() {
        var authorities = List.of(new SimpleGrantedAuthority("jps"), new SimpleGrantedAuthority("itvs"));
        var user = new LoggedInUserDetails(2L, 77L, "interviewer", "user@example.com", "user", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
        round.setInterviewers(List.of("interviewer"));
        assertFalse(service.get("candidate").canManage());
        assertThrows(InternalServerException.class, () -> service.cancelRound("candidate", "round"));
    }

    @Test
    void recruiterCanScheduleButCannotDecide() {
        service.schedule("candidate", "round", Instant.parse("2026-11-25T10:00:00Z"), 45, EvaluationLocationType.ONLINE, "Meeting");
        assertEquals(CandidateEvaluationStatus.SCHEDULED, round.getStatus());
        verify(rounds).save(round);
        round.setStatus(CandidateEvaluationStatus.COMPLETED);
        round.setResult(EvaluationResult.STRONG_HIRE);
        assertThrows(InternalServerException.class,
                () -> service.decide("candidate", CandidateEvaluationDecision.HIRE));
        assertNull(application.getEvaluationDecision());
    }

    @Test
    void hiringManagerOwnerAndAdminCanDecideOnlyAfterCompletion() {
        login(2L, "manager", false);
        assertThrows(CustomException.class, () -> service.decide("candidate", CandidateEvaluationDecision.HIRE));
        round.setStatus(CandidateEvaluationStatus.COMPLETED);
        round.setResult(EvaluationResult.STRONG_NO_HIRE);
        service.decide("candidate", CandidateEvaluationDecision.HIRE);
        assertEquals(CandidateEvaluationDecision.HIRE, application.getEvaluationDecision());
        application.setEvaluationDecision(null);
        login(9L, "owner", false);
        service.decide("candidate", CandidateEvaluationDecision.NO_HIRE);
        assertEquals(CandidateEvaluationDecision.NO_HIRE, application.getEvaluationDecision());
        application.setEvaluationDecision(null);
        login(3L, "admin", true);
        service.decide("candidate", CandidateEvaluationDecision.HIRE);
        assertEquals(CandidateEvaluationDecision.HIRE, application.getEvaluationDecision());
    }

    @Test
    void finalCompletionAssignsManagerAndDecisionClearsPendingFields() {
        service.recordResult("candidate", "round", EvaluationResult.HIRE);
        assertTrue(application.isEvaluationsCompleted());
        assertEquals(round.getStatusChangedAt(), application.getEvaluationsCompletedAt());
        assertTrue(application.isEvaluationDecisionPending());
        assertEquals(2L, application.getEvaluationDecisionPendingOnUserId());
        assertEquals("manager", application.getEvaluationDecisionPendingOnUserPublicId());
        assertEquals("Hiring Manager", application.getEvaluationDecisionPendingOnUserName());
        login(2L, "manager", false);
        service.decide("candidate", CandidateEvaluationDecision.HIRE);
        assertTrue(application.isEvaluationsCompleted());
        assertFalse(application.isEvaluationDecisionPending());
        assertNull(application.getEvaluationDecisionPendingOnUserId());
        assertNull(application.getEvaluationDecisionPendingOnUserPublicId());
        assertNull(application.getEvaluationDecisionPendingOnUserName());
    }

    @Test
    void unavailableFirstManagerFallsBackToJobOwner() {
        when(users.findByPublicIdAndDeactivatedFalseAndLockedFalse("manager")).thenReturn(Optional.empty());
        User owner = new User();
        owner.setId(9L);
        owner.setPublicId("owner");
        owner.setTenantId(2L);
        owner.setFirstName("Job");
        owner.setLastName("Owner");
        when(users.findById(9L)).thenReturn(Optional.of(owner));
        job.setHiringManagers(List.of("manager", "other-manager"));
        service.recordResult("candidate", "round", EvaluationResult.HIRE);
        assertEquals(9L, application.getEvaluationDecisionPendingOnUserId());
        assertEquals("owner", application.getEvaluationDecisionPendingOnUserPublicId());
        assertEquals("Job Owner", application.getEvaluationDecisionPendingOnUserName());
    }

    @Test
    void completingAnEarlierRoundDoesNotMarkAllEvaluationsComplete() {
        CandidateEvaluationRound next = new CandidateEvaluationRound();
        next.setJobApplicationId(7L);
        next.setPublicId("next");
        next.setOrder(1);
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round, next));
        service.recordResult("candidate", "round", EvaluationResult.HIRE);
        assertFalse(application.isEvaluationsCompleted());
        assertFalse(application.isEvaluationDecisionPending());
        assertNull(application.getEvaluationsCompletedAt());
        service.recordResult("candidate", "next", EvaluationResult.HIRE);
        assertTrue(application.isEvaluationsCompleted());
        assertEquals(next.getStatusChangedAt(), application.getEvaluationsCompletedAt());
    }

    @Test
    void cancellingLastOutstandingRoundKeepsLastCompletionTimeAndCreatesPendingDecision() {
        CandidateEvaluationRound next = new CandidateEvaluationRound();
        next.setJobApplicationId(7L);
        next.setPublicId("next");
        next.setOrder(1);
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round, next));
        service.recordResult("candidate", "round", EvaluationResult.HIRE);
        service.cancelRound("candidate", "next");
        assertTrue(application.isEvaluationsCompleted());
        assertEquals(round.getStatusChangedAt(), application.getEvaluationsCompletedAt());
        assertTrue(application.isEvaluationDecisionPending());
    }

    @Test
    void cancellingEveryRoundDoesNotCreatePendingDecision() {
        service.cancelRound("candidate", "round");
        assertEquals(CandidateEvaluationDecision.NO_HIRE, application.getEvaluationDecision());
        assertFalse(application.isEvaluationsCompleted());
        assertFalse(application.isEvaluationDecisionPending());
    }

    @Test
    void roundCompletesOnlyAfterEveryInterviewerSubmitsFeedback() {
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        round.setInterviewers(List.of("first", "second"));
        List<CandidateEvaluationFeedback> stored = new java.util.ArrayList<>();
        when(feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(any(), any())).thenAnswer(call ->
                stored.stream().filter(item -> item.getInterviewerId().equals(call.getArgument(1))).findFirst());
        when(feedbacks.findByCandidateEvaluationRoundId(any())).thenReturn(stored);
        when(feedbacks.save(any())).thenAnswer(call -> {
            CandidateEvaluationFeedback saved = call.getArgument(0);
            if (stored.stream().noneMatch(item -> item == saved)) stored.add(saved);
            return saved;
        });

        login(1L, "outsider", false);
        var request = new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(
                EvaluationResult.STRONG_HIRE, " good ", null, null);
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "round", request, true));

        login(1L, "first", false);
        service.saveFeedback("candidate", "round", request, false);
        assertFalse(stored.get(0).isSubmitted());
        assertEquals("good", stored.get(0).getOverallFeedback());
        service.saveFeedback("candidate", "round", request, true);
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, round.getStatus());
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "round", request, true));

        login(2L, "second", false);
        service.saveFeedback("candidate", "round", new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto
                .FeedbackRequest(EvaluationResult.NO_HIRE, null, null, null), true);
        assertEquals(CandidateEvaluationStatus.CONFLICTING_FEEDBACK, round.getStatus());
        assertNull(round.getResult());
        verify(rounds).save(round);
    }

    @Test
    void rejectsSubmitWithoutResultAndPendingRounds() {
        round.setInterviewers(List.of("first"));
        login(1L, "first", false);
        var request = new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(
                EvaluationResult.HIRE, null, null, null);
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "round", request, true));
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "round", request, true));
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        assertThrows(CustomException.class, () -> service.saveFeedback("candidate", "round",
                new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(null, null, null, null), true));
        verify(feedbacks, never()).save(any());
    }

    @Test
    void submittedFeedbackIsReadableByJobUsersButDraftsArePrivate() {
        round.setId(17L);
        round.setInterviewers(List.of("first", "second"));
        round.setStatus(CandidateEvaluationStatus.COMPLETED);
        round.setResult(EvaluationResult.HIRE);
        when(rounds.findByPublicIdAndJobApplicationId("round", 7L)).thenReturn(Optional.of(round));
        CandidateEvaluationFeedback submitted = new CandidateEvaluationFeedback();
        submitted.setInterviewerId("first");
        submitted.setSubmitted(true);
        submitted.setOverallFeedback("Feedback");
        submitted.setResult(EvaluationResult.HIRE);
        CandidateEvaluationFeedback draft = new CandidateEvaluationFeedback();
        draft.setInterviewerId("second");
        when(feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(17L, "first")).thenReturn(Optional.of(submitted));
        when(feedbacks.findByCandidateEvaluationRoundIdAndInterviewerId(17L, "second")).thenReturn(Optional.of(draft));

        assertEquals("Feedback", service.getSubmittedFeedback("candidate", "round", "first").overallFeedback());
        var feedbackJson = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .valueToTree(service.getSubmittedFeedback("candidate", "round", "first"));
        assertEquals(3, feedbackJson.path("result").asInt());
        assertEquals("HIRE", feedbackJson.path("result_name").asText());
        assertThrows(CustomException.class, () -> service.getSubmittedFeedback("candidate", "round", "second"));
        login(3L, "stranger", false);
        assertThrows(InternalServerException.class,
                () -> service.getSubmittedFeedback("candidate", "round", "first"));
    }

    @Test
    void evaluationResponseIdentifiesSubmittedInterviewersAndOwnFeedbackAction() {
        round.setId(17L);
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        round.setInterviewers(List.of("recruiter", "first"));
        CandidateEvaluationFeedback submitted = new CandidateEvaluationFeedback();
        submitted.setCandidateEvaluationRoundId(17L);
        submitted.setInterviewerId("first");
        submitted.setSubmitted(true);
        submitted.setResult(EvaluationResult.STRONG_HIRE);
        submitted.setSubmittedAt(Instant.parse("2026-11-25T10:00:00Z"));
        when(feedbacks.findByCandidateEvaluationRoundIdInAndSubmittedTrue(List.of(17L))).thenReturn(List.of(submitted));

        var response = service.get("candidate");
        assertEquals("recruiter", response.currentUserId());
        assertTrue(response.rounds().get(0).canEnterFeedback());
        assertEquals(List.of("first"), response.rounds().get(0).submittedInterviewers());
        var feedbackSummary = response.rounds().get(0).submittedFeedback().get(0);
        assertEquals("first", feedbackSummary.interviewerId());
        assertEquals(EvaluationResult.STRONG_HIRE, feedbackSummary.result());
        assertEquals(Instant.parse("2026-11-25T10:00:00Z"), feedbackSummary.submittedAt());
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(response);
        var summaryJson = json.path("rounds").get(0).path("submitted_feedback").get(0);
        assertEquals("first", summaryJson.path("interviewer_id").asText());
        assertEquals(0, summaryJson.path("result").asInt());
        assertEquals("STRONG_HIRE", summaryJson.path("result_name").asText());
        assertTrue(summaryJson.hasNonNull("submitted_at"));
        var options = json.path("result_options");
        assertEquals(4, options.size());
        assertEquals(0, options.get(0).path("id").asInt());
        assertEquals("STRONG_HIRE", options.get(0).path("name").asText());
        assertEquals(3, options.get(1).path("id").asInt());
        assertEquals("HIRE", options.get(1).path("name").asText());
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        assertFalse(service.get("candidate").rounds().get(0).canEnterFeedback());
    }

    @Test
    void readingEvaluationsAdvancesAndPersistsAnOverdueCurrentRound() {
        round.setId(17L);
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        round.setScheduledAt(Instant.now().minusSeconds(3600));
        round.setDurationMinutes(60);
        round.setInterviewers(List.of("recruiter"));

        var response = service.get("candidate");
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, response.rounds().get(0).status());
        assertTrue(response.rounds().get(0).canEnterFeedback());
        assertNotNull(round.getStatusChangedAt());
        verify(rounds).save(round);
        verify(positions).findForUpdate("job", 2L);
    }

    @Test
    void accessingOwnFeedbackAdvancesAnOverdueScheduledRound() {
        round.setId(17L);
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        round.setScheduledAt(Instant.now().minusSeconds(1200));
        round.setDurationMinutes(10);
        round.setInterviewers(List.of("recruiter"));
        assertFalse(service.getFeedback("candidate", "round").submitted());
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, round.getStatus());
        verify(rounds).save(round);
    }

    @Test
    void submittingFeedbackDirectlyAdvancesAnOverdueScheduledRound() {
        round.setId(17L);
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        round.setScheduledAt(Instant.now().minusSeconds(1200));
        round.setDurationMinutes(10);
        round.setInterviewers(List.of("recruiter"));
        CandidateEvaluationFeedback submitted = new CandidateEvaluationFeedback();
        submitted.setInterviewerId("recruiter");
        submitted.setSubmitted(true);
        submitted.setResult(EvaluationResult.HIRE);
        when(feedbacks.findByCandidateEvaluationRoundId(17L)).thenReturn(List.of(submitted));
        service.saveFeedback("candidate", "round",
                new com.deepconnect.ats.candidate.dto.CandidateEvaluationDto.FeedbackRequest(
                        EvaluationResult.HIRE, null, null, null), true);
        assertEquals(CandidateEvaluationStatus.COMPLETED, round.getStatus());
        assertEquals(EvaluationResult.HIRE, round.getResult());
        assertTrue(application.isEvaluationsCompleted());
        assertTrue(application.isEvaluationDecisionPending());
        verify(rounds, times(2)).save(round);
    }

    @Test
    void readingClosedOrNonEvaluatingApplicationDoesNotAdvanceRound() {
        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        round.setScheduledAt(Instant.now().minusSeconds(3600));
        round.setDurationMinutes(30);
        application.setClosed(true);
        service.get("candidate");
        application.setClosed(false);
        stage.setRoundType(RecruitmentPipelineRoundType.SCREENING);
        service.get("candidate");
        assertEquals(CandidateEvaluationStatus.SCHEDULED, round.getStatus());
        verify(rounds, never()).save(any());
    }

    @Test
    void rejectsInterviewerFromAnotherTenant() {
        User other = new User();
        other.setPublicId("other");
        other.setTenantId(3L);
        when(users.findByPublicIdInAndDeactivatedFalseAndLockedFalse(Set.of("other"))).thenReturn(Set.of(other));
        assertThrows(CustomException.class,
                () -> service.changeInterviewers("candidate", "round", List.of("other")));
        verify(rounds, never()).save(any());
    }

    @Test
    void rejectsMutationsOutsideEvaluationStage() {
        stage.setRoundType(RecruitmentPipelineRoundType.SCREENING);
        assertThrows(CustomException.class,
                () -> service.recordResult("candidate", "round", EvaluationResult.STRONG_HIRE));
        verify(rounds, never()).save(any());
    }

    @Test
    void onlyOwnerOrHiringManagerCanResolveConflictingFeedback() {
        round.setStatus(CandidateEvaluationStatus.CONFLICTING_FEEDBACK);
        assertFalse(service.get("candidate").canResolveConflict());
        assertThrows(InternalServerException.class,
                () -> service.recordResult("candidate", "round", EvaluationResult.HIRE));
        login(3L, "admin", true);
        assertTrue(service.get("candidate").canDecide());
        assertFalse(service.get("candidate").canResolveConflict());
        assertThrows(InternalServerException.class,
                () -> service.recordResult("candidate", "round", EvaluationResult.HIRE));
        verify(rounds, never()).save(any());
        login(2L, "manager", false);
        assertTrue(service.get("candidate").canResolveConflict());
        service.recordResult("candidate", "round", EvaluationResult.HIRE);
        assertEquals(CandidateEvaluationStatus.COMPLETED, round.getStatus());
        assertEquals(EvaluationResult.HIRE, round.getResult());
        round.setResult(null);
        round.setStatus(CandidateEvaluationStatus.CONFLICTING_FEEDBACK);
        login(9L, "owner", false);
        assertTrue(service.get("candidate").canResolveConflict());
        service.recordResult("candidate", "round", EvaluationResult.NO_HIRE);
        assertEquals(EvaluationResult.NO_HIRE, round.getResult());
    }

    @Test
    void readExposesOnlyPublicRoundDataAndDecisionPermission() {
        round.setName("Interview");
        round.setScheduledAt(Instant.parse("2026-11-25T10:00:00Z"));
        var response = service.get("candidate");
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(response);
        assertTrue(json.path("initialized").asBoolean());
        assertTrue(json.path("can_manage").asBoolean());
        assertFalse(json.path("can_decide").asBoolean());
        assertEquals("round", json.path("rounds").get(0).path("id").asText());
        assertEquals(0, json.path("rounds").get(0).path("status").asInt());
        assertEquals("PENDING", json.path("rounds").get(0).path("status_name").asText());
        assertTrue(json.path("rounds").get(0).path("result").isNull());
        assertTrue(json.path("rounds").get(0).path("result_name").isNull());
        assertFalse(json.path("rounds").get(0).has("job_application_id"));
        assertFalse(json.path("rounds").get(0).has("plan_round_id"));
        login(2L, "manager", false);
        assertTrue(service.get("candidate").canDecide());
        stage.setRoundType(RecruitmentPipelineRoundType.SCREENING);
        assertFalse(service.get("candidate").canManage());
        stage.setRoundType(RecruitmentPipelineRoundType.EVALUATING);
        application.setClosed(true);
        assertFalse(service.get("candidate").canManage());
    }

    @Test
    void evaluationRoundSerializesEnumIdsAndNames() {
        round.setStatus(CandidateEvaluationStatus.COMPLETED);
        round.setResult(EvaluationResult.STRONG_HIRE);
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(service.get("candidate"));
        var roundJson = json.path("rounds").get(0);
        assertEquals(5, roundJson.path("status").asInt());
        assertEquals("COMPLETED", roundJson.path("status_name").asText());
        assertEquals(0, roundJson.path("result").asInt());
        assertEquals("STRONG_HIRE", roundJson.path("result_name").asText());
    }

    @Test
    void scheduleUpdatesTimeAndDurationWithoutChangingInterviewers() {
        round.setInterviewers(List.of("interviewer"));
        var time = Instant.parse("2026-11-25T10:00:00Z");
        service.schedule("candidate", "round", time, 45, EvaluationLocationType.ONLINE, "https://example.com");
        assertEquals(time, round.getScheduledAt());
        assertEquals(45, round.getDurationMinutes());
        assertEquals(EvaluationLocationType.ONLINE, round.getLocationType());
        assertEquals("https://example.com", round.getLocation());
        var response = service.get("candidate").rounds().get(0);
        assertEquals(EvaluationLocationType.ONLINE, response.locationType());
        assertEquals("https://example.com", response.location());
        var json = new ObjectMapper().findAndRegisterModules()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).valueToTree(response);
        assertEquals("ONLINE", json.path("location_type").asText());
        assertEquals("https://example.com", json.path("location").asText());
        service.schedule("candidate", "round", time, 45, EvaluationLocationType.ONSITE, " Office ");
        assertEquals(EvaluationLocationType.ONSITE, round.getLocationType());
        assertEquals("Office", round.getLocation());
        assertNotNull(round.getStatusChangedAt());
        assertEquals(List.of("interviewer"), round.getInterviewers());
        clearInvocations(rounds);
        assertThrows(CustomException.class, () -> service.schedule("candidate", "round",
                time.plusSeconds(60), 0, EvaluationLocationType.ONSITE, "Office"));
        assertThrows(CustomException.class, () -> service.schedule("candidate", "round", time, 45, null, null));
        for (var type : EvaluationLocationType.values()) {
            assertThrows(CustomException.class, () -> service.schedule("candidate", "round", time, 45, type, null));
            assertThrows(CustomException.class, () -> service.schedule("candidate", "round", time, 45, type, ""));
            assertThrows(CustomException.class, () -> service.schedule("candidate", "round", time, 45, type, "  \t"));
        }
        assertThrows(CustomException.class, () -> service.schedule("candidate", "round", time, 45, EvaluationLocationType.ONSITE, "x".repeat(1001)));
        assertEquals(time, round.getScheduledAt());
        assertEquals(List.of("interviewer"), round.getInterviewers());
        verify(rounds, never()).save(any());
    }

    @Test
    void rejectsReschedulingWhenAnyInterviewerSubmittedFeedback() {
        round.setId(17L);
        round.setInterviewers(List.of("first", "second"));
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        Instant original = Instant.parse("2026-11-25T10:00:00Z");
        round.setScheduledAt(original);
        round.setDurationMinutes(45);
        CandidateEvaluationFeedback submitted = new CandidateEvaluationFeedback();
        submitted.setInterviewerId("first");
        submitted.setSubmitted(true);
        when(feedbacks.findByCandidateEvaluationRoundId(17L)).thenReturn(List.of(submitted));

        assertThrows(CustomException.class,
                () -> service.schedule("candidate", "round", original.plusSeconds(3600), 60, EvaluationLocationType.ONSITE, "Office"));
        assertThrows(CustomException.class, () -> service.cancelRound("candidate", "round"));
        assertEquals(CandidateEvaluationStatus.AWAITING_FEEDBACK, round.getStatus());
        assertEquals(original, round.getScheduledAt());
        assertEquals(45, round.getDurationMinutes());
        verify(rounds, never()).save(any());

        round.setStatus(CandidateEvaluationStatus.SCHEDULED);
        assertThrows(CustomException.class,
                () -> service.schedule("candidate", "round", original.plusSeconds(3600), 60, EvaluationLocationType.ONSITE, "Office"));
    }

    @Test
    void cancellingCurrentRoundAdvancesToNextAndPreservesNoResult() {
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        round.setInterviewers(List.of("first", "second"));
        round.setId(17L);
        var next = new CandidateEvaluationRound();
        next.setId(18L);
        next.setJobApplicationId(7L);
        next.setPublicId("next");
        next.setOrder(1);
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round, next));

        assertThrows(CustomException.class, () -> service.cancelRound("candidate", "next"));
        service.cancelRound("candidate", "round");
        assertEquals(CandidateEvaluationStatus.CANCELLED, round.getStatus());
        assertNull(round.getResult());
        assertNotNull(round.getStatusChangedAt());
        assertEquals(CandidateEvaluationStatus.PENDING, next.getStatus());
        assertNull(application.getEvaluationDecision());
        assertEquals("next", service.get("candidate").rounds().get(1).id());
        verify(rounds).save(round);
        assertThrows(CustomException.class, () -> service.cancelRound("candidate", "round"));
        service.cancelRound("candidate", "next");
        assertTrue(service.get("candidate").rounds().stream().allMatch(item -> item.status() == CandidateEvaluationStatus.CANCELLED));
        assertEquals(CandidateEvaluationDecision.NO_HIRE, application.getEvaluationDecision());
        verify(applications).save(application);
        assertThrows(CustomException.class, () -> service.addRound("candidate", "Extra", null,
                EvaluationPlanRoundType.CUSTOM, List.of(), "next"));
    }

    @Test
    void insertionLocksJobAndUpdatesLaterRounds() {
        CandidateEvaluationRound next = new CandidateEvaluationRound();
        next.setJobApplicationId(7L);
        next.setPublicId("next");
        next.setOrder(1);
        when(rounds.findByJobApplicationIdOrderByOrderAsc(7L)).thenReturn(List.of(round, next));

        service.addRound("candidate", "Extra", null, EvaluationPlanRoundType.CUSTOM, List.of(), "round");

        verify(positions).findForUpdate("job", 2L);
        verify(rounds).save(argThat(saved -> saved != round && saved != next
                && saved.getOrder() == 1 && saved.getJobApplicationId().equals(7L)));
        assertEquals(2, next.getOrder());
    }

    @Test
    void cannotCancelConflictingFeedback() {
        round.setStatus(CandidateEvaluationStatus.CONFLICTING_FEEDBACK);
        assertThrows(CustomException.class, () -> service.cancelRound("candidate", "round"));
        verify(rounds, never()).save(any());
    }

    @Test
    void cancellationAllowsDraftFeedbackButRequiresJobAccess() {
        round.setId(17L);
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        round.setInterviewers(List.of("first", "second"));
        CandidateEvaluationFeedback draft = new CandidateEvaluationFeedback();
        draft.setInterviewerId("first");
        when(feedbacks.findByCandidateEvaluationRoundId(17L)).thenReturn(List.of(draft));

        login(3L, "stranger", false);
        assertThrows(InternalServerException.class, () -> service.cancelRound("candidate", "round"));
        verify(rounds, never()).save(any());
        login(1L, "recruiter", false);
        service.cancelRound("candidate", "round");
        assertEquals(CandidateEvaluationStatus.CANCELLED, round.getStatus());
        verify(positions, times(2)).findForUpdate("job", 2L);
        verify(rounds).save(round);
    }

    @Test
    void allowsReschedulingWithDraftsOrFeedbackFromFormerInterviewers() {
        round.setId(17L);
        round.setInterviewers(List.of("first", "second"));
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        CandidateEvaluationFeedback draft = new CandidateEvaluationFeedback();
        draft.setInterviewerId("first");
        CandidateEvaluationFeedback former = new CandidateEvaluationFeedback();
        former.setInterviewerId("former");
        former.setSubmitted(true);
        when(feedbacks.findByCandidateEvaluationRoundId(17L)).thenReturn(List.of(draft, former));

        Instant time = Instant.parse("2026-11-25T10:00:00Z");
        service.schedule("candidate", "round", time, 60, EvaluationLocationType.ONLINE, "Meeting");
        assertEquals(CandidateEvaluationStatus.SCHEDULED, round.getStatus());
        assertEquals(time, round.getScheduledAt());
        verify(rounds).save(round);
    }

    @Test
    void allowsReschedulingSingleInterviewerWhileAwaitingFeedback() {
        round.setInterviewers(List.of("first"));
        round.setStatus(CandidateEvaluationStatus.AWAITING_FEEDBACK);
        Instant time = Instant.parse("2026-11-25T10:00:00Z");
        service.schedule("candidate", "round", time, 60, EvaluationLocationType.ONLINE, "Meeting");
        assertEquals(CandidateEvaluationStatus.SCHEDULED, round.getStatus());
        assertEquals(time, round.getScheduledAt());
        verifyNoInteractions(feedbacks);
    }

    @Test
    void deniesEvaluationReadWithoutJobAccessOrCandidateMembership() {
        login(3L, "stranger", false);
        assertThrows(InternalServerException.class, () -> service.get("candidate"));
        verify(rounds, never()).findByJobApplicationIdOrderByOrderAsc(anyLong());
        verify(users, never()).findByTenantIdAndDeactivatedFalseAndLockedFalse(anyLong());
        login(1L, "recruiter", false);
        assertThrows(CustomException.class, () -> service.get("other-candidate"));
        verify(rounds, never()).findByJobApplicationIdOrderByOrderAsc(anyLong());
        verify(users, never()).findByTenantIdAndDeactivatedFalseAndLockedFalse(anyLong());
    }

    @Test
    void resolvesTenantScopedJobAndRechecksApplicationAfterLocking() {
        service.get("candidate");
        var order = inOrder(applications, positions, rounds);
        order.verify(applications).findJobPublicIdForCandidate("candidate", 2L);
        order.verify(positions).findForUpdate("job", 2L);
        order.verify(applications).findByPublicIdAndJobPositionId("candidate", 5L);
        order.verify(rounds).findByJobApplicationIdOrderByOrderAsc(7L);

        clearInvocations(rounds);
        when(applications.findByPublicIdAndJobPositionId("candidate", 5L)).thenReturn(Optional.empty());
        assertThrows(CustomException.class, () -> service.get("candidate"));
        verifyNoInteractions(rounds);
    }

    @Test
    void rejectsCandidateFromAnotherTenantBeforeLockingOrReadingRounds() {
        var otherTenant = new LoggedInUserDetails(3L, 1L, "recruiter", "user@example.com", "user name",
                false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(otherTenant, null, List.of()));
        assertThrows(CustomException.class, () -> service.get("candidate"));
        verify(applications).findJobPublicIdForCandidate("candidate", 3L);
        verifyNoInteractions(positions, rounds, users);
    }

    @Test
    void submittedFeedbackMustBelongToCandidateRound() {
        when(rounds.findByPublicIdAndJobApplicationId("other-round", 7L)).thenReturn(Optional.empty());
        assertThrows(CustomException.class,
                () -> service.getSubmittedFeedback("candidate", "other-round", "first"));
        verifyNoInteractions(feedbacks);
    }
}
