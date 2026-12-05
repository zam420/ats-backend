package com.deepconnect.ats.screeningquestionsform.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.screeningquestionsform.controller.ScreeningQuestionsFormController;
import com.deepconnect.ats.screeningquestionsform.model.ScreeningQuestionsForm;
import com.deepconnect.ats.screeningquestionsform.repo.ScreeningQuestionRepository;
import com.deepconnect.ats.screeningquestionsform.repo.ScreeningQuestionsFormRepository;
import com.deepconnect.ats.screeningquestionsform.repo.ScreeningQuestionsFormShareRepository;
import com.deepconnect.ats.user.service.UserServiceV2;

class ScreeningQuestionsFormDeletionTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean ScreeningQuestionsFormService service() { return mock(ScreeningQuestionsFormService.class); }
        @Bean ScreeningQuestionsFormController controller(ScreeningQuestionsFormService service) {
            return new ScreeningQuestionsFormController(service);
        }
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void systemDeletionRequiresSystemAdminPermission() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "screeningQuestionsForms.maxControls", "40",
                    "screeningQuestionsForms.rtLabelMaxLength", "1000",
                    "screeningQuestionsForms.nonRTLabelMaxLength", "100")));
            context.register(Config.class);
            context.refresh();
            ScreeningQuestionsFormController controller = context.getBean(ScreeningQuestionsFormController.class);
            ScreeningQuestionsFormService service = context.getBean(ScreeningQuestionsFormService.class);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("sqte"))));
            assertThrows(AccessDeniedException.class, () -> controller.deactivateSystemTemplate("system"));
            verify(service, never()).deactivateSystemTemplate("system");

            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("sqtsa"))));
            assertDoesNotThrow(() -> controller.deactivateSystemTemplate("system"));
            verify(service).deactivateSystemTemplate("system");
            assertThrows(AccessDeniedException.class, () -> controller.deactivate("normal"));
        }
    }

    @Test
    void systemDeletionOnlyAcceptsSystemTemplates() {
        ScreeningQuestionsFormRepository repository = mock(ScreeningQuestionsFormRepository.class);
        ScreeningQuestionsFormService service = new ScreeningQuestionsFormService(
                mock(UserServiceV2.class), mock(EnumsResService.class),
                new ScreeningQuestionsFormAccessService(), repository,
                mock(ScreeningQuestionRepository.class), mock(ScreeningQuestionsFormShareRepository.class));
        LoggedInUserDetails admin = new LoggedInUserDetails(2L, 3L, "admin", "user@example.test", "admin",
                false, false, List.of(new SimpleGrantedAuthority("sqtsa")));
        ScreeningQuestionsForm system = new ScreeningQuestionsForm();
        system.setTenantId(1L);
        system.setOwnerId(4L);
        system.setIsPublicForAll(true);
        ScreeningQuestionsForm normal = new ScreeningQuestionsForm();
        normal.setTenantId(2L);
        normal.setOwnerId(3L);
        normal.setIsPublicForAll(false);
        when(repository.findByDeactivatedFalseAndPublicId("system")).thenReturn(Optional.of(system));
        when(repository.findByDeactivatedFalseAndPublicId("normal")).thenReturn(Optional.of(normal));

        try (MockedStatic<AuthService> auth = Mockito.mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(admin);
            service.deactivateSystemTemplate("system");
            assertTrue(system.getDeactivated());
            verify(repository).save(same(system));
            assertThrows(InternalServerException.class, () -> service.deactivateSystemTemplate("normal"));
            verify(repository, never()).save(same(normal));
        }
    }
}
