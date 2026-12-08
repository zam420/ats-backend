package com.deepconnect.ats.job.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Locale;
import java.sql.DriverManager;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.context.support.ResourceBundleMessageSource;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.service.LocalizationService;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.department.repo.DepartmentRepository;
import com.deepconnect.ats.evaluationplan.service.EvaluationPlanService;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateRes;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.service.EmailTemplateService;
import com.deepconnect.ats.job.dto.JobAutomatedEmails;
import com.deepconnect.ats.job.dto.JobPositionReq;
import com.deepconnect.ats.job.dto.JobPositionDetailsRes;
import com.deepconnect.ats.job.enums.JobFunction;
import com.deepconnect.ats.job.enums.CurrencyType;
import com.deepconnect.ats.job.enums.ExpatSponsorshipType;
import com.deepconnect.ats.job.enums.JobWorkArrangementType;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.repo.JobEvaluationPlanRoundRepository;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.repo.JobScreeningQuestionRepository;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.jobapplication.service.JobApplicationService;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineService;
import com.deepconnect.ats.screeningquestionsform.service.ScreeningQuestionsFormService;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.tenant.model.Tenant;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import jakarta.validation.Validation;

class JobFunctionDepartmentTest {
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final JobPositionRepository positions = mock(JobPositionRepository.class);
    private final LocalizationService localization = mock(LocalizationService.class);
    private final UserServiceV2 users = mock(UserServiceV2.class);
    private final EmailTemplateService emailTemplates = mock(EmailTemplateService.class);
    private final JobPositionService service = new JobPositionService(
            mock(EvaluationPlanService.class), mock(RecruitmentPipelineService.class),
            mock(JobPositionAccessService.class), mock(ScreeningQuestionsFormService.class),
            mock(JobApplicationService.class), users, new EnumsResService(localization), emailTemplates,
            positions, mock(JobEvaluationPlanRoundRepository.class), mock(JobRecruitmentPipelineRoundRepository.class),
            mock(JobScreeningQuestionRepository.class), mock(JobApplicationRepository.class), departments);

    @BeforeEach
    void authenticate() {
        var user = new LoggedInUserDetails(2L, 1L, "user", "user@example.com", "user", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        ReflectionTestUtils.setField(service, "shortDescriptionMaxWords", 70);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private JobPositionReq request() {
        var req = new JobPositionReq();
        req.setTitle("Engineer");
        req.setDescription("Description");
        req.setRequisitionId("REQ1");
        req.setDepartment("dept");
        req.setJobFunction(JobFunction.ENGINEERING.getId());
        return req;
    }

    private void save(JobPosition position, JobPositionReq request) {
        ReflectionTestUtils.invokeMethod(service, "save", position, request, false, false, false, null);
    }

    @Test
    void jobFunctionIsRequiredOnRequests() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var violations = factory.getValidator().validate(new JobPositionReq());
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("jobFunction")));
        }
    }

    @Test
    void jobFunctionIsRequiredOnTheEntity() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var job = new JobPosition();
            var validator = factory.getValidator();
            var violations = validator.validateProperty(job, "jobFunction");
            assertEquals(1, violations.size());
            assertEquals("{field.job.jobFunction}{validation.notBlank}", violations.iterator().next().getMessageTemplate());
            job.setJobFunction(JobFunction.ENGINEERING);
            assertTrue(validator.validateProperty(job, "jobFunction").isEmpty());
        }
    }

    @Test
    void savesValidDepartmentAndFunction() {
        var department = new Department();
        department.setId(42L);
        department.setPublicId("dept");
        department.setTenantId(2L);
        when(departments.findByDeactivatedFalseAndPublicId("dept")).thenReturn(Optional.of(department));
        when(positions.save(any(JobPosition.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var job = new JobPosition();
        var req = request();
        req.setMinSalary("100");
        req.setMaxSalary("200");
        req.setSalaryCurrency(CurrencyType.USD.getId());
        req.setExpatSponsorship(ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY.getId());
        save(job, req);
        assertEquals(42L, job.getDepartmentId());
        assertEquals("dept", job.getDepartmentPublicId());
        assertEquals(JobFunction.ENGINEERING, job.getJobFunction());
        assertEquals("100", job.getMinSalary());
        assertEquals("200", job.getMaxSalary());
        assertEquals(CurrencyType.USD, job.getSalaryCurrency());
        assertEquals(ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY, job.getExpatSponsorship());

        job.setTenant(new Tenant());
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var json = mapper.valueToTree(JobPositionDetailsRes.from(job));
        assertEquals("dept", json.get("department").asText());
        assertEquals("100", json.get("min_salary").asText());
        assertEquals(CurrencyType.USD.getId(), json.get("salary_currency").asInt());
        assertEquals(ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY.getId(), json.get("expat_sponsorship").asInt());
        assertFalse(json.has("department_id"));
        assertFalse(json.has("department_public_id"));
        req.setMinSalary(null);
        req.setMaxSalary(null);
        req.setSalaryCurrency(null);
        save(job, req);
        assertNull(job.getMinSalary());
        assertNull(job.getMaxSalary());
        assertNull(job.getSalaryCurrency());
    }

    @Test
    void validatesRemoteOnlyOnsiteAndSalaryLength() {
        var req = new JobPositionReq();
        assertEquals(ExpatSponsorshipType.NOT_SUPPORTED.getId(), req.getExpatSponsorship());
        assertEquals(ExpatSponsorshipType.NOT_SUPPORTED, new JobPosition().getExpatSponsorship());
        assertEquals(ExpatSponsorshipType.NOT_SUPPORTED, JobPosition.builder().build().getExpatSponsorship());
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            req.setWorkLocation(List.of(0));
            req.setWorkArrangementType(JobWorkArrangementType.ONSITE.getId());
            assertFalse(validator.validateProperty(req, "validWorkLocationArrangement").isEmpty());
            req.setWorkLocation(List.of(0, 0));
            assertFalse(validator.validateProperty(req, "validWorkLocationArrangement").isEmpty());
            req.setWorkLocation(List.of(0, 501));
            assertTrue(validator.validateProperty(req, "validWorkLocationArrangement").isEmpty());
            req.setWorkLocation(List.of(0));
            req.setWorkArrangementType(JobWorkArrangementType.REMOTE.getId());
            assertTrue(validator.validateProperty(req, "validWorkLocationArrangement").isEmpty());
            req.setMinSalary("x".repeat(50));
            req.setMaxSalary("x".repeat(51));
            assertTrue(validator.validateProperty(req, "minSalary").isEmpty());
            assertFalse(validator.validateProperty(req, "maxSalary").isEmpty());
        }
    }

    @Test
    void filtersIncludeCurrencyAndSponsorshipOptions() {
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var filters = service.getFilters();
        assertTrue(filters.getCurrencyTypes().stream().anyMatch(option -> option.getId().equals(CurrencyType.CNY.getId())));
        assertEquals(4, filters.getExpatSponsorshipTypes().size());
    }

    @Test
    void automatedEmailSettingsValidateAccessTypeAndRoundTrip() {
        var acknowledgement = mock(EmailTemplateRes.class);
        when(acknowledgement.getId()).thenReturn("ack");
        when(acknowledgement.getEmailTemplateType()).thenReturn(EmailTemplateType.APPLICATION_ACKNOWLEDGEMTN);
        var rejection = mock(EmailTemplateRes.class);
        when(rejection.getId()).thenReturn("reject");
        when(rejection.getEmailTemplateType()).thenReturn(EmailTemplateType.REJECTION);
        when(emailTemplates.findAllAsList()).thenReturn(List.of(acknowledgement, rejection));
        var job = new JobPosition();
        var settings = new JobAutomatedEmails();
        settings.setApplicationAcknowledgementTemplate("ack");
        settings.setRejectionTemplate("reject");
        settings.setFutureHireRejectionTemplate("reject");
        ReflectionTestUtils.invokeMethod(service, "updateAutomatedEmails", job, settings);
        assertEquals("ack", JobAutomatedEmails.from(job).getApplicationAcknowledgementTemplate());
        assertEquals("reject", JobAutomatedEmails.from(job).getFutureHireRejectionTemplate());
        assertEquals(2, service.getFilters().getEmailTemplates().size());
        job.setTenant(new Tenant());
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var json = mapper.valueToTree(JobPositionDetailsRes.from(job));
        assertEquals("ack", json.get("automated_emails").get("application_acknowledgement_template").asText());
        assertEquals("reject", json.get("automated_emails").get("future_hire_rejection_template").asText());
        assertFalse(json.get("automated_emails").has("valid_rejection_templates"));

        settings.setOnlineEvaluationInviteTemplate("reject");
        assertThrows(InternalServerException.class,
            () -> ReflectionTestUtils.invokeMethod(service, "updateAutomatedEmails", job, settings));
        settings.setOnlineEvaluationInviteTemplate("inaccessible");
        assertThrows(InternalServerException.class,
            () -> ReflectionTestUtils.invokeMethod(service, "updateAutomatedEmails", job, settings));
        settings.setOnlineEvaluationInviteTemplate(null);
        settings.setRejectionTemplate(null);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(settings).isEmpty());
        }
        when(emailTemplates.findAllAsList()).thenReturn(List.of());
        ReflectionTestUtils.invokeMethod(service, "updateAutomatedEmails", job, settings);
        assertEquals("ack", job.getApplicationAcknowledgementTemplate());
        assertNull(job.getRejectionTemplate());
        assertEquals("reject", JobAutomatedEmails.from(job).getFutureHireRejectionTemplate());
    }

    @Test
    void omittedEmailSettingsPreserveExistingJobConfiguration() {
        var department = new Department();
        department.setId(42L);
        department.setPublicId("dept");
        department.setTenantId(2L);
        when(departments.findByDeactivatedFalseAndPublicId("dept")).thenReturn(Optional.of(department));
        when(positions.save(any(JobPosition.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var job = new JobPosition();
        job.setRejectionTemplate("reject");
        save(job, request());
        assertEquals("reject", job.getRejectionTemplate());
        verifyNoInteractions(emailTemplates);
    }

    @Test
    void automatedEmailMigrationDefaultsExistingJobsToDisabled() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:job_emails");
                var statement = connection.createStatement();
                var migration = getClass().getResourceAsStream("/sql/sprint_57.sql")) {
            assertNotNull(migration);
            statement.execute("CREATE TABLE job_position (id BIGINT PRIMARY KEY)");
            statement.execute("INSERT INTO job_position (id) VALUES (1)");
            for (String sql : new String(migration.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
            try (var result = statement.executeQuery("SELECT application_acknowledgement_template, rejection_template, future_hire_rejection_template, online_evaluation_invite_template, onsite_evaluation_invite_template FROM job_position")) {
                assertTrue(result.next());
                for (int i = 1; i <= 5; i++) assertNull(result.getString(i));
            }
        }
    }

    @Test
    void optionsHaveLabelsInEverySupportedLocale() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("localization/enums/enums");
        messages.setDefaultEncoding("UTF-8");
        for (var locale : List.of(Locale.US, Locale.GERMANY, Locale.FRANCE,
                new Locale("es", "ES"), new Locale("pt", "PT"), Locale.SIMPLIFIED_CHINESE)) {
            for (var currency : CurrencyType.values()) {
                assertEquals(currency.name(), messages.getMessage(currency.getKey(), null, locale));
            }
            for (var sponsorship : ExpatSponsorshipType.values()) {
                assertFalse(messages.getMessage(sponsorship.getKey(), null, locale).isBlank());
            }
        }
        assertEquals("Supported (Local residents only)", messages.getMessage(
                ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY.getKey(), null, Locale.US));
    }

    @Test
    void migrationDefaultsExistingAndNewJobs() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:job_configuration");
                var statement = connection.createStatement();
                var migration = getClass().getResourceAsStream("/sql/sprint_56.sql")) {
            assertNotNull(migration);
            statement.execute("CREATE TABLE job_position (id BIGINT PRIMARY KEY)");
            statement.execute("INSERT INTO job_position (id) VALUES (1)");
            for (String sql : new String(migration.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
            statement.execute("INSERT INTO job_position (id) VALUES (2)");
            try (var result = statement.executeQuery("SELECT expat_sponsorship FROM job_position ORDER BY id")) {
                assertTrue(result.next());
                assertEquals("NOT_SUPPORTED", result.getString(1));
                assertTrue(result.next());
                assertEquals("NOT_SUPPORTED", result.getString(1));
                assertFalse(result.next());
            }
        }
    }

    @Test
    void rejectsMissingOrOtherTenantDepartment() {
        var job = new JobPosition();
        when(departments.findByDeactivatedFalseAndPublicId("dept")).thenReturn(Optional.empty());
        assertThrows(InternalServerException.class, () -> save(job, request()));
        var department = new Department();
        department.setTenantId(999L);
        when(departments.findByDeactivatedFalseAndPublicId("dept")).thenReturn(Optional.of(department));
        assertThrows(InternalServerException.class, () -> save(job, request()));
        verify(positions, never()).save(any());
    }

    @Test
    void filtersIncludeTenantDepartmentsWithOnlyRequestedFields() {
        var department = new Department();
        department.setPublicId("team");
        department.setName("Team");
        department.setDescription("Internal description");
        department.setParentDepartmentName("Engineering");
        department.setParentDepartmentPublicId("parent");
        when(departments.findAllForTenantAdmin(2L)).thenReturn(List.of(department));
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));

        var options = service.getFilters().getDepartments();
        verify(departments).findAllForTenantAdmin(2L);
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var json = mapper.valueToTree(options.get(0));
        assertEquals(4, json.size());
        assertEquals("team", json.get("id").asText());
        assertEquals("Engineering", json.get("parent").asText());
        assertEquals("parent", json.get("parent_id").asText());
        assertFalse(json.has("description"));
    }

    @Test
    void filtersIncludeTheSameActiveUsersAsTheInterviewerEndpoint() {
        var interviewer = new UserSummaryRes("user-id", "Interviewer", "user@example.com");
        when(users.findActiveUsersForTenant()).thenReturn(List.of(interviewer));
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));

        var filters = service.getFilters();
        verify(users).findActiveUsersForTenant();
        assertEquals(List.of(interviewer), filters.getInterviewers());
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var json = mapper.valueToTree(filters).get("interviewers").get(0);
        assertEquals(3, json.size());
        assertEquals("user-id", json.get("id").asText());
        assertEquals("Interviewer", json.get("name").asText());
        assertEquals("user@example.com", json.get("email").asText());
    }

    @Test
    void bothFilterResponsesProvideAllJobFunctions() {
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var staff = service.getFilters().getJobFunctions();
        var candidate = service.getFiltersForCandidates().getJobFunctions();
        assertEquals(35, staff.size());
        assertEquals(staff, candidate);
        assertTrue(staff.stream().anyMatch(option -> option.getId().equals(JobFunction.ENGINEERING.getId())
                && option.getName().equals(JobFunction.ENGINEERING.getKey())));
    }

    @Test
    void candidateFiltersProvideAllSponsorshipOptions() {
        when(localization.getLocalizedString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        var options = service.getFiltersForCandidates().getExpatSponsorshipTypes();
        assertEquals(ExpatSponsorshipType.values().length, options.size());
        assertTrue(options.stream().anyMatch(option -> option.getId().equals(ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY.getId())
                && option.getName().equals(ExpatSponsorshipType.SUPPORTED_LOCAL_RESIDENTS_ONLY.getKey())));
    }

    @Test
    void everyLocaleDefinesJobFunctionsAndValidationField() throws IOException {
        for (String locale : List.of("en_US", "de_DE", "fr_FR", "es_ES", "pt_PT", "zh_CN")) {
            Properties enums = loadProperties("/localization/enums/enums_" + locale + ".properties");
            Properties fields = loadProperties("/localization/field/field_" + locale + ".properties");
            for (JobFunction function : JobFunction.values()) {
                assertNotNull(enums.getProperty(function.getKey()), locale + ": " + function.getKey());
                assertFalse(enums.getProperty(function.getKey()).isBlank());
            }
            assertNotNull(fields.getProperty("field.job.jobFunction"), locale);
            assertFalse(fields.getProperty("field.job.jobFunction").isBlank());
        }
        assertEquals("Ingenieurwesen", loadProperties("/localization/enums/enums_de_DE.properties")
                .getProperty(JobFunction.ENGINEERING.getKey()));
        assertEquals("工程", loadProperties("/localization/enums/enums_zh_CN.properties")
                .getProperty(JobFunction.ENGINEERING.getKey()));
    }

    private Properties loadProperties(String resource) throws IOException {
        var properties = new Properties();
        try (var reader = new InputStreamReader(
                java.util.Objects.requireNonNull(getClass().getResourceAsStream(resource), resource), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
