package com.deepconnect.ats.jobapplication.repo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Tuple;

class JobApplicationDateQueryTest {
    @Entity(name = "DateQueryApplication")
    @Table(name = "date_test_application")
    static class Application {
        @Id
        Long id;
        Long candidateUserId;
        Long jobPositionId;
        LocalDateTime createdAt;

        protected Application() {}

        Application(long id, long candidateUserId, long jobPositionId, LocalDateTime createdAt) {
            this.id = id;
            this.candidateUserId = candidateUserId;
            this.jobPositionId = jobPositionId;
            this.createdAt = createdAt;
        }
    }

    @Test
    void returnsTheEarliestApplicationForTheRequestedCandidateAndJobs() throws Exception {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:application_dates;DB_CLOSE_DELAY=-1",
                "hibernate.hbm2ddl.auto", "create-drop")).build();
        try (SessionFactory factory = new MetadataSources(registry).addAnnotatedClass(Application.class)
                .buildMetadata().buildSessionFactory(); var session = factory.openSession()) {
            session.beginTransaction();
            LocalDateTime first = LocalDateTime.of(2026, 1, 1, 12, 0);
            session.persist(new Application(1, 7, 11, first));
            session.persist(new Application(2, 7, 11, first.plusDays(2)));
            session.persist(new Application(3, 8, 12, first.plusDays(1)));
            session.persist(new Application(4, 7, 13, first.plusDays(3)));
            session.flush();
            String jpql = JobApplicationRepository.class
                    .getMethod("findApplicationDates", Long.class, java.util.Collection.class)
                    .getAnnotation(Query.class).value().replace("from JobApplication ", "from DateQueryApplication ");
            List<Tuple> dates = session.createQuery(jpql, Tuple.class)
                    .setParameter("candidateUserId", 7L)
                    .setParameter("positionIds", List.of(11L, 12L))
                    .getResultList();
            assertEquals(1, dates.size());
            assertEquals(11L, dates.get(0).get("jobPositionId"));
            assertEquals(first, dates.get(0).get("appliedAt"));
            session.getTransaction().rollback();
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
