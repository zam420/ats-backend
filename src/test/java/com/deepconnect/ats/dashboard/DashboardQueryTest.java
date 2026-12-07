package com.deepconnect.ats.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import com.deepconnect.ats.dashboard.repo.DashboardRepository;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Tuple;

class DashboardQueryTest {
    @Entity(name = "JobPosition")
    @Table(name = "dashboard_test_job")
    static class Job {
        @Id Long id;
        Long tenantId;
        @Enumerated(EnumType.STRING) JobStatus status;
        LocalDateTime publishedAt;
        LocalDateTime closedAt;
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
        protected Application() {}
        Application(long id, Job job, long stage, LocalDateTime createdAt) {
            this.id = id; this.jobPosition = job; this.recruitmentPipelineStage = stage; this.createdAt = createdAt;
        }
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
            session.beginTransaction();
            LocalDateTime start = LocalDateTime.of(2026, 6, 1, 0, 0);
            LocalDateTime end = start.plusWeeks(1);
            Job own = new Job(1, 7, JobStatus.OPEN, start, null);
            Job old = new Job(2, 7, JobStatus.CLOSED, start.minusDays(1), end.minusSeconds(1));
            Job other = new Job(3, 8, JobStatus.OPEN, start, null);
            session.persist(own); session.persist(old); session.persist(other);
            session.persist(new Stage(1, 1, RecruitmentPipelineRoundType.APPLIED));
            session.persist(new Stage(2, 1, RecruitmentPipelineRoundType.CUSTOM));
            session.persist(new Stage(3, 1, RecruitmentPipelineRoundType.ONBOARDED));
            session.persist(new Stage(4, 3, RecruitmentPipelineRoundType.APPLIED));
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
            session.flush();

            assertEquals(1L, count(session, "countActiveJobs", null, null));
            assertEquals(1L, count(session, "countPublished", start, end));
            assertEquals(1L, count(session, "countClosedJobs", start, end));
            assertEquals(2L, count(session, "countNewApplications", start, end));
            assertEquals(1L, count(session, "countOnboarded", start, end));
            List<Tuple> stages = group(session, "countOpenApplicationsByStage", null, null);
            assertEquals(3, stages.size());
            assertEquals(1L, stages.stream().filter(row -> row.get("type") == RecruitmentPipelineRoundType.CUSTOM)
                    .findFirst().orElseThrow().get("total"));
            List<Tuple> closed = group(session, "countClosedApplications", start, end);
            assertEquals(1, closed.size());
            assertEquals(JobApplicationCloseType.REJECTED, closed.get(0).get("type"));
            assertEquals(1L, closed.get(0).get("total"));
            session.getTransaction().rollback();
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    private String query(String method, boolean dated) throws Exception {
        return DashboardRepository.class.getMethod(method, dated
                ? new Class<?>[] {Long.class, LocalDateTime.class, LocalDateTime.class}
                : new Class<?>[] {Long.class}).getAnnotation(Query.class).value();
    }

    private long count(Session session, String method, LocalDateTime start, LocalDateTime end) throws Exception {
        var query = session.createQuery(query(method, start != null), Long.class).setParameter("tenantId", 7L);
        if (start != null) query.setParameter("start", start).setParameter("end", end);
        return query.getSingleResult();
    }

    private List<Tuple> group(Session session, String method, LocalDateTime start, LocalDateTime end) throws Exception {
        var query = session.createQuery(query(method, start != null), Tuple.class).setParameter("tenantId", 7L);
        if (start != null) query.setParameter("start", start).setParameter("end", end);
        return query.getResultList();
    }
}
