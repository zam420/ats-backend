package com.deepconnect.ats.user.repo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.web.server.ResponseStatusException;

import com.deepconnect.ats.rbac.model.UserRole;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.user.dto.UserSearchQuery;
import com.deepconnect.ats.user.model.User;

class UserManagementSpecificationTest {
    private static SessionFactory factory;

    @BeforeAll
    static void setUp() {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:managed_users;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.show_sql", "false")).build();
        factory = new MetadataSources(registry).addAnnotatedClass(User.class).addAnnotatedClass(UserRole.class)
                .addAnnotatedClass(Tenant.class).buildMetadata().buildSessionFactory();
        try (Session session = factory.openSession()) {
            session.beginTransaction();
            session.createNativeQuery("SET REFERENTIAL_INTEGRITY FALSE").executeUpdate();
            add(session, 10L, "Alice", "Zeal", "alice@example.test", "rec", false, false, false, 1);
            add(session, 10L, "Bob", "Yellow", "bob@example.test", "hra", false, true, false, 2);
            add(session, 10L, "Cathy", "Xavier", "cathy@example.test", "itv", true, true, true, 3);
            add(session, 10L, "Dan", "White", "dan@example.test", "hm", false, false, true, 4);
            add(session, 10L, "Hidden", "Admin", "admin@example.test", "sa", false, false, false, 5);
            add(session, 20L, "Other", "Tenant", "other@example.test", "rec", false, false, false, 6);
            session.getTransaction().commit();
        }
    }

    private static void add(Session session, long tenantId, String first, String last, String email,
            String role, boolean locked, boolean pending, boolean deactivated, int day) {
        User user = new User();
        user.setTenantId(tenantId);
        user.setFirstName(first);
        user.setLastName(last);
        user.setEmail(email);
        user.setLocked(locked);
        user.setDeactivated(deactivated);
        user.setInvitationTokenHash(pending ? first : null);
        session.persist(user);
        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setUserPublicId(user.getPublicId());
        userRole.setRoleId((long) day);
        userRole.setRoleCode(role);
        session.persist(userRole);
        session.flush();
        session.createMutationQuery("update User u set u.joinDate = :date where u.id = :id")
                .setParameter("date", LocalDateTime.of(2026, 1, day, 15, 30))
                .setParameter("id", user.getId()).executeUpdate();
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) factory.close();
    }

    private Page<User> find(UserSearchQuery filters, Boolean deactivated, boolean locked, boolean admin,
            int page, int size) {
        try (Session session = factory.openSession()) {
            UserRepository repository = new JpaRepositoryFactory(session).getRepository(UserRepository.class);
            return repository.findAll(UserManagementSpecification.create(10L, deactivated, locked, admin, filters),
                    PageRequest.of(page, size));
        }
    }

    private List<String> names(Page<User> users) {
        return users.getContent().stream().map(User::getFirstName).toList();
    }

    @Test
    void filtersBeforePaginationAndPreservesTenantAndAdminRestrictions() {
        UserSearchQuery q = new UserSearchQuery();
        q.setName("aliCe z");
        q.setEmail("EXAMPLE");
        q.setRole("rec");
        q.setUserStatus("active");
        q.setJoinDate(LocalDate.of(2026, 1, 1));
        Page<User> result = find(q, null, false, false, 0, 1);
        assertEquals(1, result.getTotalElements());
        assertEquals(List.of("Alice"), names(result));
        q.setName("%");
        assertEquals(0, find(q, null, false, false, 0, 1).getTotalElements());
        q.setName(null);
        q.setRole("sa");
        q.setEmail(null);
        q.setUserStatus(null);
        q.setJoinDate(null);
        assertEquals(0, find(q, null, false, false, 0, 10).getTotalElements());
        assertEquals(List.of("Hidden"), names(find(q, null, false, true, 0, 10)));
    }

    @Test
    void statusPriorityAndTabFiltersAreCombined() {
        UserSearchQuery q = new UserSearchQuery();
        q.setUserStatus("locked");
        assertEquals(List.of("Cathy"), names(find(q, null, true, false, 0, 10)));
        q.setUserStatus("invitation_pending");
        assertEquals(List.of("Bob"), names(find(q, null, false, false, 0, 10)));
        q.setUserStatus("inactive");
        assertEquals(List.of("Dan"), names(find(q, true, false, false, 0, 10)));
        assertEquals(0, find(q, false, false, false, 0, 10).getTotalElements());
    }

    @Test
    void sortsEveryColumnBeforePaginationInBothDirections() {
        Map<String, List<String>> expected = Map.of(
                "name", List.of("Alice", "Bob", "Cathy", "Dan"),
                "email", List.of("Alice", "Bob", "Cathy", "Dan"),
                "roles", List.of("Dan", "Bob", "Cathy", "Alice"),
                "user_status", List.of("Alice", "Dan", "Bob", "Cathy"),
                "join_date", List.of("Alice", "Bob", "Cathy", "Dan"));
        expected.forEach((field, ascending) -> {
            UserSearchQuery q = new UserSearchQuery();
            q.setOrderBy(field);
            q.setIsAsc(true);
            assertEquals(ascending.subList(2, 4), names(find(q, null, false, false, 1, 2)), field);
            q.setIsAsc(false);
            assertEquals(List.of(ascending.get(1), ascending.get(0)), names(find(q, null, false, false, 1, 2)), field);
        });
    }

    @Test
    void rejectsUnsupportedFiltersAndSortFields() {
        UserSearchQuery q = new UserSearchQuery();
        q.setOrderBy("password");
        assertThrows(ResponseStatusException.class, () -> find(q, null, false, false, 0, 10));
        q.setOrderBy(null);
        q.setUserStatus("other");
        assertThrows(ResponseStatusException.class, () -> find(q, null, false, false, 0, 10));
    }
}
