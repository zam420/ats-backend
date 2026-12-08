package com.deepconnect.ats.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import com.deepconnect.ats.dashboard.repo.DashboardRepository;
import com.deepconnect.ats.dashboard.enums.DashboardScope;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Tuple;

public class DashboardQueryTest {
    @Entity(name = "JobPosition")
    @Table(name = "dashboard_test_job")
    static class Job {
        @Id Long id;
        Long tenantId;
        @Enumerated(EnumType.STRING) JobStatus status;
        LocalDateTime publishedAt;
        LocalDateTime closedAt;
        Long ownerId;
        String recruiters;
        String hiringManagers;
        protected Job() {}
        Job(long id, long tenantId, JobStatus status, LocalDateTime publishedAt, LocalDateTime closedAt) {
            this.id = id; this.tenantId = tenantId; this.status = status;
            this.publishedAt = publishedAt; this.closedAt = closedAt;
        }
    }

    @Entity(name = "JobRecruitmentPipelineRound")
    @Table(name = "dashboard_test_stage")
    static class Stage {
        @Id Long id;
        Long jobPositionId;
        @Enumerated(EnumType.STRING) RecruitmentPipelineRoundType roundType;
        protected Stage() {}
        Stage(long id, long jobId, RecruitmentPipelineRoundType type) {
            this.id = id; this.jobPositionId = jobId; this.roundType = type;
        }
    }

    @Entity(name = "JobApplication")
    @Table(name = "dashboard_test_application")
    static class Application {
        @Id Long id;
        @ManyToOne Job jobPosition;
        Long recruitmentPipelineStage;
        boolean closed;
        @Enumerated(EnumType.STRING) JobApplicationCloseType applicationCloseType;
        LocalDateTime createdAt;
        LocalDateTime closedAt;
        LocalDateTime onBoardedDateTime;
        boolean evaluationsCompleted;
        Instant evaluationsCompletedAt;
        boolean evaluationDecisionPending;
        Long evaluationDecisionPendingOnUserId;
        protected Application() {}
        Application(long id, Job job, long stage, LocalDateTime createdAt) {
            this.id = id; this.jobPosition = job; this.recruitmentPipelineStage = stage; this.createdAt = createdAt;
        }
    }

    @Entity(name = "CandidateEvaluationRound")
    @Table(name = "dashboard_test_evaluation_round")
    static class Round {
        @Id Long id;
        Long jobApplicationId;
        @Enumerated(EnumType.STRING) CandidateEvaluationStatus status;
        Instant statusChangedAt;
        Instant scheduledAt;
        String interviewers;
        protected Round() {}
        Round(long id, long applicationId, CandidateEvaluationStatus status, Instant changed, Instant scheduled, String interviewers) {
            this.id = id; this.jobApplicationId = applicationId; this.status = status;
            this.statusChangedAt = changed; this.scheduledAt = scheduled; this.interviewers = interviewers;
        }
    }

    @Entity(name = "CandidateEvaluationFeedback")
    @Table(name = "dashboard_test_feedback")
    static class Feedback {
        @Id Long id;
        Long candidateEvaluationRoundId;
        String interviewerId;
        boolean submitted;
        Instant submittedAt;
        protected Feedback() {}
        Feedback(long id, long roundId, String interviewer, boolean submitted, Instant submittedAt) {
            this.id = id; this.candidateEvaluationRoundId = roundId; this.interviewerId = interviewer;
            this.submitted = submitted; this.submittedAt = submittedAt;
        }
    }

    public static int jsonContains(String json, String candidate) throws Exception {
        if (json == null || candidate == null) return 0;
        var mapper = new ObjectMapper();
        var array = mapper.readTree(json);
        var values = mapper.readTree(candidate);
        for (var item : values) {
            boolean found = false;
            for (var existing : array) if (existing.equals(item)) found = true;
            if (!found) return 0;
        }
        return 1;
    }

    @Test
    void evaluationCountsRespectPeriodTenantAndIndividualAssignments() throws Exception {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:dashboard_evaluations;DB_CLOSE_DELAY=-1",
                "hibernate.hbm2ddl.auto", "create-drop")).build();
        try (SessionFactory factory = new MetadataSources(registry).addAnnotatedClass(Job.class)
                .addAnnotatedClass(Application.class).addAnnotatedClass(Round.class).addAnnotatedClass(Feedback.class)
                .buildMetadata().buildSessionFactory(); var session = factory.openSession()) {
            session.doWork(connection -> connection.createStatement().execute(
                    "CREATE ALIAS JSON_CONTAINS FOR 'com.deepconnect.ats.dashboard.DashboardQueryTest.jsonContains'"));
            session.beginTransaction();
            LocalDateTime reference = LocalDateTime.of(2026, 6, 1, 3, 0);
            Instant start = StatisticsPeriod.ONE_DAY.start(reference).toInstant(ZoneOffset.UTC);
            Instant end = StatisticsPeriod.ONE_DAY.endExclusive(reference).toInstant(ZoneOffset.UTC);
            Job own = new Job(1, 7, JobStatus.OPEN, null, null);
            own.ownerId = 11L; own.recruiters = null;
            Job recruited = new Job(2, 7, JobStatus.OPEN, null, null);
            recruited.ownerId = 12L; recruited.recruiters = "[\"self\"]";
            Job unrelated = new Job(3, 7, JobStatus.OPEN, null, null);
            unrelated.ownerId = 12L; unrelated.recruiters = "[\"other\"]";
            unrelated.hiringManagers = "[\"other\",\"self\"]";
            Job foreign = new Job(4, 8, JobStatus.OPEN, null, null);
            foreign.ownerId = 11L; foreign.recruiters = "[\"self\"]";
            foreign.hiringManagers = "[\"self\"]";
            for (Job job : List.of(own, recruited, unrelated, foreign)) session.persist(job);
            Application first = new Application(1, own, 1, null);
            first.evaluationsCompleted = true; first.evaluationsCompletedAt = start;
            first.evaluationDecisionPending = true; first.evaluationDecisionPendingOnUserId = 11L;
            Application second = new Application(2, recruited, 1, null);
            second.evaluationsCompleted = true; second.evaluationsCompletedAt = end;
            second.evaluationDecisionPending = true; second.evaluationDecisionPendingOnUserId = 11L;
            Application third = new Application(3, unrelated, 1, null);
            third.evaluationsCompleted = true; third.evaluationsCompletedAt = start.plusSeconds(1);
            third.evaluationDecisionPending = true; third.evaluationDecisionPendingOnUserId = 11L;
            Application other = new Application(4, foreign, 1, null);
            other.evaluationsCompleted = true; other.evaluationsCompletedAt = start;
            other.evaluationDecisionPending = true; other.evaluationDecisionPendingOnUserId = 11L;
            Application outsidePeriod = new Application(5, own, 1, null);
            Application recruiterCompleted = new Application(6, recruited, 1, null);
            recruiterCompleted.evaluationsCompleted = true; recruiterCompleted.evaluationsCompletedAt = start;
            recruiterCompleted.evaluationDecisionPending = true; recruiterCompleted.evaluationDecisionPendingOnUserId = 12L;
            for (Application app : List.of(first, second, third, other, outsidePeriod, recruiterCompleted)) session.persist(app);
            for (Round round : List.of(
                    new Round(1, 1, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(2, 2, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(3, 3, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(4, 1, CandidateEvaluationStatus.PENDING, null, null, null),
                    new Round(5, 1, CandidateEvaluationStatus.PENDING, end, null, null),
                    new Round(6, 1, CandidateEvaluationStatus.SCHEDULED, null, start, "[\"self\",\"other\"]"),
                    new Round(7, 1, CandidateEvaluationStatus.SCHEDULED, start, end, "[\"self\"]"),
                    new Round(8, 3, CandidateEvaluationStatus.SCHEDULED, null, start, "[\"other\"]"),
                    new Round(9, 1, CandidateEvaluationStatus.AWAITING_FEEDBACK, start, null, "[\"self\"]"),
                    new Round(10, 3, CandidateEvaluationStatus.AWAITING_FEEDBACK, start, null, "[\"other\"]"),
                    new Round(11, 1, CandidateEvaluationStatus.AWAITING_FEEDBACK, end, null, "[\"self\"]"),
                    new Round(12, 4, CandidateEvaluationStatus.SCHEDULED, start, start, "[\"self\"]"),
                    new Round(13, 1, CandidateEvaluationStatus.SCHEDULED, null, start.plusSeconds(8 * 3600), "[\"self\"]"),
                    new Round(14, 1, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(15, 1, CandidateEvaluationStatus.PENDING, start.plusSeconds(1), null, null),
                    new Round(16, 2, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(17, 3, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(18, 4, CandidateEvaluationStatus.PENDING, start, null, null),
                    new Round(19, 5, CandidateEvaluationStatus.PENDING, end, null, null),
                    new Round(20, 1, CandidateEvaluationStatus.AWAITING_FEEDBACK, start, null, "[\"self\"]"),
                    new Round(21, 3, CandidateEvaluationStatus.SCHEDULED, null, start, "[\"self\"]"),
                    new Round(22, 3, CandidateEvaluationStatus.AWAITING_FEEDBACK, start, null, "[\"self\"]"),
                    new Round(23, 2, CandidateEvaluationStatus.SCHEDULED, null, start, "[\"other\"]"),
                    new Round(24, 2, CandidateEvaluationStatus.AWAITING_FEEDBACK, start, null, "[\"other\"]")))
                session.persist(round);
            for (Feedback feedback : List.of(
                    new Feedback(1, 6, "self", true, start),
                    new Feedback(2, 9, "self", false, start),
                    new Feedback(3, 9, "other", true, start),
                    new Feedback(4, 9, "self", true, end),
                    new Feedback(5, 12, "self", true, start),
                    new Feedback(6, 21, "self", true, start)))
                session.persist(feedback);
            session.flush();
            assertEquals(3L, instantCount(session, "countCompletedEvaluations", start, end, DashboardScope.HRA, null, null));
            assertEquals(2L, instantCount(session, "countCompletedEvaluations", start, end, DashboardScope.RECRUITER, null, null));
            assertEquals(1L, instantCount(session, "countCompletedEvaluations", start, end, DashboardScope.HIRING_MANAGER, null, null));
            assertEquals(3L, instantCount(session, "countPendingDecisions", start, end, DashboardScope.HRA, null, null));
            assertEquals(2L, instantCount(session, "countPendingDecisions", start, end, DashboardScope.RECRUITER, null, null));
            assertEquals(1L, instantCount(session, "countPendingDecisions", start, end, DashboardScope.HIRING_MANAGER, null, null));
            assertEquals(2L, instantCount(session, "countMyPendingDecisions", start, end, DashboardScope.HRA, 11L, null));
            assertEquals(2L, instantCount(session, "countMySubmittedFeedback", start, end, DashboardScope.HRA, null, "self"));
            var query = session.createQuery(DashboardRepository.class.getMethod("countEvaluationRounds",
                    Long.class, String.class, Long.class, String.class, Instant.class, Instant.class).getAnnotation(Query.class).value(), Tuple.class)
                    .setParameter("tenantId", 7L).setParameter("scope", DashboardScope.HRA.name()).setParameter("userId", 11L).setParameter("userPublicId", "self")
                    .setParameter("start", start).setParameter("end", end);
            var grouped = query.getResultList();
            for (var expected : List.of(
                    Map.entry(CandidateEvaluationStatus.PENDING, List.of(3L, 2L)),
                    Map.entry(CandidateEvaluationStatus.SCHEDULED, List.of(5L, 3L)),
                    Map.entry(CandidateEvaluationStatus.AWAITING_FEEDBACK, List.of(5L, 3L)))) {
                var row = grouped.stream().filter(item -> item.get("status") == expected.getKey()).findFirst().orElseThrow();
                assertEquals(expected.getValue().get(0), row.get("total"));
                assertEquals(expected.getValue().get(1), row.get("mine"));
            }
            assertEquals(3, grouped.size());
            query.setParameter("scope", DashboardScope.RECRUITER.name());
            var recruiterGroups = query.getResultList();
            for (var expected : List.of(
                    Map.entry(CandidateEvaluationStatus.PENDING, List.of(2L, 2L)),
                    Map.entry(CandidateEvaluationStatus.SCHEDULED, List.of(3L, 3L)),
                    Map.entry(CandidateEvaluationStatus.AWAITING_FEEDBACK, List.of(3L, 3L)))) {
                var row = recruiterGroups.stream().filter(item -> item.get("status") == expected.getKey()).findFirst().orElseThrow();
                assertEquals(expected.getValue().get(0), row.get("total"));
                assertEquals(expected.getValue().get(1), row.get("mine"));
            }
            query.setParameter("scope", DashboardScope.HIRING_MANAGER.name());
            var managerGroups = query.getResultList();
            for (var expected : List.of(
                    Map.entry(CandidateEvaluationStatus.PENDING, List.of(1L, 2L)),
                    Map.entry(CandidateEvaluationStatus.SCHEDULED, List.of(2L, 3L)),
                    Map.entry(CandidateEvaluationStatus.AWAITING_FEEDBACK, List.of(2L, 3L)))) {
                var row = managerGroups.stream().filter(item -> item.get("status") == expected.getKey()).findFirst().orElseThrow();
                assertEquals(expected.getValue().get(0), row.get("total"));
                assertEquals(expected.getValue().get(1), row.get("mine"));
            }
            query.setParameter("scope", DashboardScope.HRA.name());
            query.setParameter("userId", 99L).setParameter("userPublicId", "unassigned");
            var unassigned = query.getResultList().stream()
                    .filter(item -> item.get("status") == CandidateEvaluationStatus.PENDING).findFirst().orElseThrow();
            assertEquals(3L, unassigned.get("total"));
            assertEquals(0L, unassigned.get("mine"));
            session.getTransaction().rollback();
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    private long instantCount(Session session, String method, Instant start, Instant end, DashboardScope scope, Long userId, String publicId) throws Exception {
        boolean scoped = method.equals("countCompletedEvaluations") || method.equals("countPendingDecisions");
        Class<?>[] params = scoped ? new Class<?>[] {Long.class, String.class, Long.class, String.class, Instant.class, Instant.class}
                : userId != null ? new Class<?>[] {Long.class, Long.class, Instant.class, Instant.class}
                : publicId != null ? new Class<?>[] {Long.class, String.class, Instant.class, Instant.class}
                : new Class<?>[] {Long.class, Instant.class, Instant.class};
        var hql = DashboardRepository.class.getMethod(method, params).getAnnotation(Query.class).value();
        var query = session.createQuery(hql, Long.class).setParameter("tenantId", 7L)
                .setParameter("start", start).setParameter("end", end);
        if (scoped) query.setParameter("scope", scope.name()).setParameter("userId", 11L).setParameter("userPublicId", "self");
        else {
            if (userId != null) query.setParameter("userId", userId);
            if (publicId != null) query.setParameter("userPublicId", publicId);
        }
        return query.getSingleResult();
    }

    @Test
    void aggregatesOnlyTheRequestedTenantAndUsesHalfOpenDateWindows() throws Exception {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:dashboard;DB_CLOSE_DELAY=-1",
                "hibernate.hbm2ddl.auto", "create-drop")).build();
        try (SessionFactory factory = new MetadataSources(registry).addAnnotatedClass(Job.class)
                .addAnnotatedClass(Stage.class).addAnnotatedClass(Application.class)
                .buildMetadata().buildSessionFactory(); var session = factory.openSession()) {
            session.doWork(connection -> connection.createStatement().execute(
                    "CREATE ALIAS JSON_CONTAINS FOR 'com.deepconnect.ats.dashboard.DashboardQueryTest.jsonContains'"));
            session.beginTransaction();
            LocalDateTime start = LocalDateTime.of(2026, 6, 1, 0, 0);
            LocalDateTime end = start.plusWeeks(1);
            Job own = new Job(1, 7, JobStatus.OPEN, start, null);
            Job old = new Job(2, 7, JobStatus.CLOSED, start.minusDays(1), end.minusSeconds(1));
            Job other = new Job(3, 8, JobStatus.OPEN, start, null);
            Job unrelated = new Job(4, 7, JobStatus.OPEN, start, end.minusSeconds(1));
            own.ownerId = 11L; own.recruiters = "[\"self\"]";
            old.ownerId = 12L; old.recruiters = "[\"self\"]";
            other.ownerId = 11L; other.recruiters = "[\"self\"]";
            unrelated.ownerId = 12L; unrelated.recruiters = "[\"other\"]";
            unrelated.hiringManagers = "[\"self\"]";
            other.hiringManagers = "[\"self\"]";
            session.persist(own); session.persist(old); session.persist(other); session.persist(unrelated);
            session.persist(new Stage(1, 1, RecruitmentPipelineRoundType.APPLIED));
            session.persist(new Stage(2, 1, RecruitmentPipelineRoundType.CUSTOM));
            session.persist(new Stage(3, 1, RecruitmentPipelineRoundType.ONBOARDED));
            session.persist(new Stage(4, 3, RecruitmentPipelineRoundType.APPLIED));
            session.persist(new Stage(5, 4, RecruitmentPipelineRoundType.APPLIED));
            session.persist(new Stage(6, 4, RecruitmentPipelineRoundType.ONBOARDED));
            session.persist(new Stage(7, 2, RecruitmentPipelineRoundType.APPLIED));
            session.persist(new Stage(8, 2, RecruitmentPipelineRoundType.ONBOARDED));
            session.persist(new Application(1, own, 1, start));
            session.persist(new Application(2, own, 2, start.minusDays(1)));
            var onboarded = new Application(3, own, 3, start);
            onboarded.onBoardedDateTime = start;
            session.persist(onboarded);
            var rejected = new Application(4, own, 1, end);
            rejected.closed = true;
            rejected.applicationCloseType = JobApplicationCloseType.REJECTED;
            rejected.closedAt = end.minusSeconds(1);
            session.persist(rejected);
            session.persist(new Application(5, other, 4, start));
            session.persist(new Application(6, unrelated, 5, start));
            var otherOnboarded = new Application(7, unrelated, 6, start);
            otherOnboarded.onBoardedDateTime = start;
            session.persist(otherOnboarded);
            var otherRejected = new Application(8, unrelated, 5, start);
            otherRejected.closed = true;
            otherRejected.applicationCloseType = JobApplicationCloseType.REJECTED;
            otherRejected.closedAt = start;
            session.persist(otherRejected);
            session.persist(new Application(9, old, 7, start));
            var recruitedOnboarded = new Application(10, old, 8, start);
            recruitedOnboarded.onBoardedDateTime = start;
            session.persist(recruitedOnboarded);
            var recruitedRejected = new Application(11, old, 7, start);
            recruitedRejected.closed = true;
            recruitedRejected.applicationCloseType = JobApplicationCloseType.REJECTED;
            recruitedRejected.closedAt = start;
            session.persist(recruitedRejected);
            session.flush();

            assertEquals(2L, count(session, "countActiveJobs", DashboardScope.HRA, null, null));
            assertEquals(1L, count(session, "countActiveJobs", DashboardScope.RECRUITER, null, null));
            assertEquals(1L, count(session, "countActiveJobs", DashboardScope.HIRING_MANAGER, null, null));
            assertEquals(2L, count(session, "countPublished", DashboardScope.HRA, start, end));
            assertEquals(1L, count(session, "countPublished", DashboardScope.RECRUITER, start, end));
            assertEquals(1L, count(session, "countPublished", DashboardScope.HIRING_MANAGER, start, end));
            assertEquals(2L, count(session, "countClosedJobs", DashboardScope.HRA, start, end));
            assertEquals(1L, count(session, "countClosedJobs", DashboardScope.RECRUITER, start, end));
            assertEquals(1L, count(session, "countClosedJobs", DashboardScope.HIRING_MANAGER, start, end));
            assertEquals(8L, count(session, "countNewApplications", DashboardScope.HRA, start, end));
            assertEquals(5L, count(session, "countNewApplications", DashboardScope.RECRUITER, start, end));
            assertEquals(3L, count(session, "countNewApplications", DashboardScope.HIRING_MANAGER, start, end));
            assertEquals(3L, count(session, "countOnboarded", DashboardScope.HRA, start, end));
            assertEquals(2L, count(session, "countOnboarded", DashboardScope.RECRUITER, start, end));
            assertEquals(1L, count(session, "countOnboarded", DashboardScope.HIRING_MANAGER, start, end));
            List<Tuple> stages = group(session, "countOpenApplicationsByStage", DashboardScope.HRA, null, null);
            assertEquals(3, stages.size());
            assertEquals(1L, stages.stream().filter(row -> row.get("type") == RecruitmentPipelineRoundType.CUSTOM)
                    .findFirst().orElseThrow().get("total"));
            assertEquals(3L, stages.stream().filter(row -> row.get("type") == RecruitmentPipelineRoundType.APPLIED)
                    .findFirst().orElseThrow().get("total"));
            List<Tuple> recruiterStages = group(session, "countOpenApplicationsByStage", DashboardScope.RECRUITER, null, null);
            assertEquals(2L, recruiterStages.stream().filter(row -> row.get("type") == RecruitmentPipelineRoundType.APPLIED)
                    .findFirst().orElseThrow().get("total"));
            List<Tuple> managerStages = group(session, "countOpenApplicationsByStage", DashboardScope.HIRING_MANAGER, null, null);
            assertEquals(1L, managerStages.stream().filter(row -> row.get("type") == RecruitmentPipelineRoundType.APPLIED)
                    .findFirst().orElseThrow().get("total"));
            List<Tuple> closed = group(session, "countClosedApplications", DashboardScope.HRA, start, end);
            assertEquals(1, closed.size());
            assertEquals(JobApplicationCloseType.REJECTED, closed.get(0).get("type"));
            assertEquals(3L, closed.get(0).get("total"));
            assertEquals(2L, group(session, "countClosedApplications", DashboardScope.RECRUITER, start, end).get(0).get("total"));
            assertEquals(1L, group(session, "countClosedApplications", DashboardScope.HIRING_MANAGER, start, end).get(0).get("total"));
            session.getTransaction().rollback();
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    private String query(String method, boolean dated) throws Exception {
        return DashboardRepository.class.getMethod(method, dated
                ? new Class<?>[] {Long.class, String.class, Long.class, String.class, LocalDateTime.class, LocalDateTime.class}
                : new Class<?>[] {Long.class, String.class, Long.class, String.class}).getAnnotation(Query.class).value();
    }

    private long count(Session session, String method, DashboardScope scope, LocalDateTime start, LocalDateTime end) throws Exception {
        var query = session.createQuery(query(method, start != null), Long.class).setParameter("tenantId", 7L)
                .setParameter("scope", scope.name()).setParameter("userId", 11L).setParameter("userPublicId", "self");
        if (start != null) query.setParameter("start", start).setParameter("end", end);
        return query.getSingleResult();
    }

    private List<Tuple> group(Session session, String method, DashboardScope scope, LocalDateTime start, LocalDateTime end) throws Exception {
        var query = session.createQuery(query(method, start != null), Tuple.class).setParameter("tenantId", 7L)
                .setParameter("scope", scope.name()).setParameter("userId", 11L).setParameter("userPublicId", "self");
        if (start != null) query.setParameter("start", start).setParameter("end", end);
        return query.getResultList();
    }
}
