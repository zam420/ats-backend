package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateRes;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.model.EmailTemplateShare;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateShareRepository;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.service.UserServiceV2;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class EmailTemplateListVisibilityTest {
    private static SessionFactory factory;
    private static final List<EmailTemplateType> TYPES = List.of(
            EmailTemplateType.USER_INVITATION, EmailTemplateType.PASSWORD_RESET,
            EmailTemplateType.CANDIDATE_ACCOUNT_ACTIVATION, EmailTemplateType.REJECTION,
            EmailTemplateType.ONLINE_EVALUATION_INVITE);

    @BeforeAll
    static void setUp() {
        var registry = new StandardServiceRegistryBuilder().applySettings(Map.of(
                "hibernate.connection.driver_class", "org.h2.Driver",
                "hibernate.connection.url", "jdbc:h2:mem:email_visibility;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.hbm2ddl.auto", "create-drop")).build();
        factory = new MetadataSources(registry)
                .addAnnotatedClass(EmailTemplate.class).addAnnotatedClass(EmailTemplateShare.class)
                .addAnnotatedClass(User.class).addAnnotatedClass(Tenant.class).addAnnotatedClass(TenantSmtpAccount.class)
                .buildMetadata().buildSessionFactory();
        try (var session = factory.openSession()) {
            session.beginTransaction();
            session.createNativeMutationQuery("SET REFERENTIAL_INTEGRITY FALSE").executeUpdate();
            for (String group : List.of("owned", "shared", "system")) {
                for (int i = 0; i < TYPES.size(); i++) {
                    var template = EmailTemplate.builder()
                            .name(group + i).subject("Subject").content("<p>Body</p>")
                            .fromEmailAddress("test@example.com").emailTemplateType(TYPES.get(i))
                            .isPublicForAll(group.equals("system"))
                            .isPublicForTenant(group.equals("shared") && i != 0).build();
                    template.setCreatedByUserId(1L);
                    template.setCreatedByUserPublicId("user");
                    template.setTenantId(group.equals("system") ? 9L : 2L);
                    template.setOwnerId(group.equals("owned") ? 1L : 3L);
                    template.setOwnerPublicId(group.equals("owned") ? "user" : "other");
                    template.setOwnerName("Owner");
                    session.persist(template);
                    if (group.equals("shared") && i == 0) {
                        session.persist(EmailTemplateShare.builder().emailTemplateId(template.getId())
                                .emailTemplatePublicId(template.getPublicId()).userId(1L).userPublicId("user").build());
                    }
                }
            }
            var otherTenant = EmailTemplate.builder().name("otherTenant").subject("Subject").content("Body")
                    .fromEmailAddress("test@example.com").emailTemplateType(EmailTemplateType.REJECTION).build();
            otherTenant.setCreatedByUserId(1L);
            otherTenant.setCreatedByUserPublicId("user");
            otherTenant.setTenantId(99L);
            otherTenant.setOwnerId(3L);
            otherTenant.setOwnerPublicId("other");
            otherTenant.setOwnerName("Owner");
            session.persist(otherTenant);
            session.persist(EmailTemplateShare.builder().emailTemplateId(otherTenant.getId())
                    .emailTemplatePublicId(otherTenant.getPublicId()).userId(1L).userPublicId("user").build());
            session.getTransaction().commit();
        }
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) factory.close();
    }

    @Test
    void filtersBeforePaginationForEveryTabAndKeepsAllTypesForEta() {
        try (var session = factory.openSession(); var auth = mockStatic(AuthService.class)) {
            session.beginTransaction();
            var repository = new JpaRepositoryFactory(session).getRepository(EmailTemplateRepository.class);
            var enums = mock(EnumsResService.class);
            var localization = mock(LocalizationService.class);
            when(enums.getLocalizationService()).thenReturn(localization);
            when(localization.getLocalizedString(anyString())).thenAnswer(call -> call.getArgument(0));
            var service = new EmailTemplateService(enums, mock(UserServiceV2.class), new EmailTemplateAccessService(),
                    repository, mock(EmailTemplateShareRepository.class), mock(TenantRepository.class));
            var user = new LoggedInUserDetails(2L, 1L, "user", "user@example.test", "User", false, false, List.of());
            var admin = new LoggedInUserDetails(2L, 1L, "user", "user@example.test", "User", false, false,
                    List.of(new SimpleGrantedAuthority("eta")));
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            auth.when(AuthService::getLoggedInTenantId).thenReturn(2L);

            var selectable = service.findAllAsList();
            assertEquals(6, selectable.size());
            assertEquals(Set.of(EmailTemplateType.REJECTION, EmailTemplateType.ONLINE_EVALUATION_INVITE),
                    selectable.stream().map(EmailTemplateRes::getEmailTemplateType).collect(Collectors.toSet()));

            var query = new AtsPageQuery();
            query.setPageSize(1);
            query.setOrderBy("name");
            query.setIsAsc(true);
            var firstPageResponses = responses(service, query);
            for (var response : firstPageResponses) {
                assertEquals(1, response.getDataList().size());
                assertEquals(EmailTemplateType.REJECTION, response.getDataList().get(0).getEmailTemplateType());
            }
            assertEquals(List.of(2L, 2L, 2L, 6L), firstPageResponses.stream().map(AtsPageRsp::getTotalCount).toList());
            query.setPageNum(2);
            for (var response : responses(service, query)) {
                assertEquals(1, response.getDataList().size());
                assertEquals(EmailTemplateType.ONLINE_EVALUATION_INVITE, response.getDataList().get(0).getEmailTemplateType());
            }

            var systemAdmin = new LoggedInUserDetails(2L, 1L, "user", "user@example.test", "User", false, false,
                    List.of(new SimpleGrantedAuthority("etsa")));
            auth.when(AuthService::getLoggedInUser).thenReturn(systemAdmin);
            assertEquals(List.of(2L, 2L, 2L, 6L), responses(service, query).stream().map(AtsPageRsp::getTotalCount).toList());

            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            assertEquals(15, service.findAllAsList().size());
            query.setPageNum(1);
            query.setPageSize(100);
            var adminResponses = responses(service, query);
            assertEquals(List.of(5L, 5L, 5L, 15L), adminResponses.stream().map(AtsPageRsp::getTotalCount).toList());
            for (var response : adminResponses) {
                Set<EmailTemplateType> actual = response.getDataList().stream()
                        .map(EmailTemplateRes::getEmailTemplateType).collect(Collectors.toSet());
                assertEquals(Set.copyOf(TYPES), actual);
            }
            session.getTransaction().commit();
        }
    }

    private static List<AtsPageRsp<EmailTemplateRes>> responses(EmailTemplateService service, AtsPageQuery query) {
        return List.of(service.findAllForPlanOwner(query), service.findAllSharedWithUser(query),
                service.findAllSystemTemplates(query), service.findAll(query));
    }
}
