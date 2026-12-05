package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateReq;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.model.EmailTemplateShare;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateShareRepository;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.service.UserServiceV2;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class EmailTemplateDefaultConcurrencyTest {
    private static SessionFactory factory;

    @BeforeAll
    static void setUp() {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:email_defaults;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.hbm2ddl.auto", "create-drop")).build();
        factory = new MetadataSources(registry)
                .addAnnotatedClass(EmailTemplate.class).addAnnotatedClass(EmailTemplateShare.class)
                .addAnnotatedClass(User.class).addAnnotatedClass(Tenant.class).addAnnotatedClass(TenantSmtpAccount.class)
                .buildMetadata().buildSessionFactory();
        try (Session session = factory.openSession()) {
            session.beginTransaction();
            session.createNativeMutationQuery("SET REFERENTIAL_INTEGRITY FALSE").executeUpdate();
            session.createNativeMutationQuery("CREATE TABLE email_template_default_lock (id int PRIMARY KEY)").executeUpdate();
            session.createNativeMutationQuery("INSERT INTO email_template_default_lock VALUES (1)").executeUpdate();
            session.createNativeMutationQuery("ALTER TABLE email_template ADD active_default_type varchar(40)"
                    + " GENERATED ALWAYS AS (CASE WHEN is_public_for_all = 1 AND deactivated = 0"
                    + " AND is_default_system_template = 1 THEN email_template_type ELSE NULL END)").executeUpdate();
            session.createNativeMutationQuery("CREATE UNIQUE INDEX uk_email_template_active_default_type"
                    + " ON email_template(active_default_type)").executeUpdate();
            session.createNativeMutationQuery("ALTER TABLE email_template ADD active_brand_default_type varchar(40)"
                    + " GENERATED ALWAYS AS (CASE WHEN is_public_for_all = 0 AND deactivated = 0"
                    + " AND is_default_brand_template = 1 THEN email_template_type ELSE NULL END)").executeUpdate();
            session.createNativeMutationQuery("CREATE UNIQUE INDEX uk_email_template_brand_default"
                    + " ON email_template(tenant_id, active_brand_default_type)").executeUpdate();
            session.getTransaction().commit();
        }
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) factory.close();
    }

    @Test
    void concurrentFirstSavesCreateOnlyOneDefault() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> { create("First", start); return null; });
            var second = executor.submit(() -> { create("Second", start); return null; });
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            try (Session session = factory.openSession()) {
                assertEquals(2L, session.createQuery("select count(t) from EmailTemplate t where t.isPublicForAll = true", Long.class).getSingleResult());
                assertEquals(1L, session.createQuery("select count(t) from EmailTemplate t where t.isDefaultSystemTemplate = true",
                        Long.class).getSingleResult());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void defaultLookupUsesActiveTemplatesInTheCorrectScope() {
        try (Session session = factory.openSession()) {
            session.beginTransaction();
            var brand = brandTemplate("Lookup brand", 50L, true);
            brand.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            var otherBrand = brandTemplate("Lookup other brand", 51L, true);
            otherBrand.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            var system = brandTemplate("Lookup system", 52L, false);
            system.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            system.setIsPublicForAll(true);
            system.setIsDefaultSystemTemplate(true);
            var inactive = brandTemplate("Lookup inactive", 53L, true);
            inactive.setEmailTemplateType(EmailTemplateType.PASSWORD_RESET);
            inactive.setDeactivated(true);
            session.persist(brand);
            session.persist(otherBrand);
            session.persist(system);
            session.persist(inactive);
            session.flush();
            var repository = new JpaRepositoryFactory(session).getRepository(EmailTemplateRepository.class);
            assertEquals(brand.getId(), repository.findBrandDefault(50L, EmailTemplateType.PASSWORD_RESET).orElseThrow().getId());
            assertEquals(otherBrand.getId(), repository.findBrandDefault(51L, EmailTemplateType.PASSWORD_RESET).orElseThrow().getId());
            assertEquals(true, repository.findBrandDefault(53L, EmailTemplateType.PASSWORD_RESET).isEmpty());
            assertEquals(system.getId(), repository.findSystemDefault(EmailTemplateType.PASSWORD_RESET).orElseThrow().getId());
            assertEquals(true, repository.findSystemDefault(EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION).isEmpty());
            session.getTransaction().rollback();
        }
    }

    @Test
    void activeOwnerTenantLookupUsesTypeRatherThanId() {
        try (Session session = factory.openSession()) {
            session.beginTransaction();
            Tenant owner = new Tenant();
            owner.setName("Owner");
            owner.setType(TenantType.OWNER);
            owner.setOwnerId(2L);
            owner.setOwnerPublicId("user");
            owner.setCreatedByUserId(2L);
            owner.setCreatedByUserPublicId("user");
            session.persist(owner);
            session.flush();
            var repository = new JpaRepositoryFactory(session).getRepository(TenantRepository.class);
            assertEquals(owner.getId(), repository.findByDeactivatedFalseAndType(TenantType.OWNER).orElseThrow().getId());
            owner.setDeactivated(true);
            session.flush();
            assertEquals(true, repository.findByDeactivatedFalseAndType(TenantType.OWNER).isEmpty());
            session.getTransaction().rollback();
        }
    }

    @Test
    void concurrentBrandSelectionsReplaceOnlyTheSameTenantsDefault() throws Exception {
        String firstId;
        String secondId;
        String otherTenantId;
        try (Session session = factory.openSession()) {
            session.beginTransaction();
            var first = brandTemplate("Brand First", 1L, false);
            var second = brandTemplate("Brand Second", 1L, false);
            var otherTenant = brandTemplate("Other Brand", 3L, true);
            session.persist(first);
            session.persist(second);
            session.persist(otherTenant);
            firstId = first.getPublicId();
            secondId = second.getPublicId();
            otherTenantId = otherTenant.getPublicId();
            session.getTransaction().commit();
        }
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> { selectBrandDefault(firstId, "Brand First", start); return null; });
            var second = executor.submit(() -> { selectBrandDefault(secondId, "Brand Second", start); return null; });
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        try (Session session = factory.openSession()) {
            assertEquals(1L, session.createQuery("select count(t) from EmailTemplate t where t.tenantId = 1"
                    + " and t.isPublicForAll = false and t.isDefaultBrandTemplate = true", Long.class).getSingleResult());
            assertEquals(true, session.createQuery("select t.isDefaultBrandTemplate from EmailTemplate t where t.publicId = :id", Boolean.class)
                    .setParameter("id", otherTenantId).getSingleResult());
            session.beginTransaction();
            org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
                session.createMutationQuery("update EmailTemplate t set t.isDefaultBrandTemplate = true"
                        + " where t.publicId in (:first, :second)")
                        .setParameter("first", firstId).setParameter("second", secondId).executeUpdate();
                session.flush();
            });
            session.getTransaction().rollback();
        }
    }

    private EmailTemplate brandTemplate(String name, Long tenantId, boolean isDefault) {
        var template = new EmailTemplate();
        template.setName(name);
        template.setSubject("Subject");
        template.setContent("<p>{{INVITATION_LINK}}</p>");
        template.setFromEmailAddress("system@example.test");
        template.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
        template.setTenantId(tenantId);
        template.setOwnerId(2L);
        template.setOwnerPublicId("user");
        template.setOwnerName("User");
        template.setCreatedByUserId(2L);
        template.setCreatedByUserPublicId("user");
        template.setIsDefaultBrandTemplate(isDefault);
        return template;
    }

    private void selectBrandDefault(String id, String name, CountDownLatch start) throws Exception {
        try (Session session = factory.openSession(); MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            var user = new LoggedInUserDetails(1L, 2L, "user", "user@example.test", "User", false, false,
                    List.of(new SimpleGrantedAuthority("eta")));
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            auth.when(AuthService::getLoggedInTenantId).thenReturn(null);
            var repository = new JpaRepositoryFactory(session).getRepository(EmailTemplateRepository.class);
            var service = new EmailTemplateService(mock(EnumsResService.class), mock(UserServiceV2.class),
                    mock(EmailTemplateAccessService.class), repository, mock(EmailTemplateShareRepository.class),
                    mock(TenantRepository.class));
            ReflectionTestUtils.setField(service, "systemDefaultEmail", "system@example.test");
            var request = new EmailTemplateReq();
            request.setId(id);
            request.setName(name);
            request.setSubject("Subject");
            request.setContent("<p>{{INVITATION_LINK}}</p>");
            request.setFromEmailAddress("system@example.test");
            request.setEmailTemplateType(EmailTemplateType.USER_INVITATION);
            request.setIsDefaultBrandTemplate(true);
            session.beginTransaction();
            start.await();
            service.update(request);
            session.getTransaction().commit();
        }
    }

    private void create(String name, CountDownLatch start) throws Exception {
        try (Session session = factory.openSession(); MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            var user = new LoggedInUserDetails(1L, 2L, "user", "user@example.test", "User", false, false, List.of());
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            auth.when(AuthService::getLoggedInTenantId).thenReturn(null);
            var repository = new JpaRepositoryFactory(session).getRepository(EmailTemplateRepository.class);
            var service = new EmailTemplateService(mock(EnumsResService.class), mock(UserServiceV2.class),
                    mock(EmailTemplateAccessService.class), repository, mock(EmailTemplateShareRepository.class),
                    mock(TenantRepository.class));
            ReflectionTestUtils.setField(service, "systemDefaultEmail", "system@example.test");
            var request = new EmailTemplateReq();
            request.setName(name);
            request.setSubject("Subject");
            request.setContent("Body");
            request.setFromEmailAddress("system@example.test");
            request.setEmailTemplateType(EmailTemplateType.REJECTION);
            session.beginTransaction();
            start.await();
            service.createSystemTemplate(request);
            session.getTransaction().commit();
        }
    }
}
