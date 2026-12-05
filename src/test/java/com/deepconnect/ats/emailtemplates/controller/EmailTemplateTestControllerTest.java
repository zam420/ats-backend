package com.deepconnect.ats.emailtemplates.controller;

import com.deepconnect.ats.emailtemplates.dto.EmailTemplateTestReq;
import com.deepconnect.ats.emailtemplates.service.EmailTemplateService;
import com.deepconnect.ats.emailtemplates.service.EmailTemplateTestService;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmailTemplateTestControllerTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean EmailTemplateService templates() { return mock(EmailTemplateService.class); }
        @Bean EmailTemplateTestService tests() { return mock(EmailTemplateTestService.class); }
        @Bean EmailTemplateController controller(EmailTemplateService templates, EmailTemplateTestService tests) {
            return new EmailTemplateController(templates, tests);
        }
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void receivesCurrentDraftValues() throws Exception {
        var tests = mock(EmailTemplateTestService.class);
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var mvc = MockMvcBuilders.standaloneSetup(new EmailTemplateController(mock(EmailTemplateService.class), tests))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        when(tests.test(eq("template"), any())).thenReturn(new TenantSmtpTestService.TestResult(true, null));
        mvc.perform(post("/api/emailtemplate/template/test").contentType(MediaType.APPLICATION_JSON)
                .content("{\"from_email_address\":\"sender@example.test\",\"subject\":\"Draft\","
                        + "\"content\":\"<p>{{BRAND_NAME}}</p>\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.sent").value(true));
        verify(tests).test(eq("template"), argThat(req -> req.getFromEmailAddress().equals("sender@example.test")
                && req.getSubject().equals("Draft") && req.getContent().equals("<p>{{BRAND_NAME}}</p>")));
        mvc.perform(post("/api/emailtemplate/template/test").contentType(MediaType.APPLICATION_JSON)
                .content("{\"from_email_address\":\"sender@example.test\",\"subject\":\"\",\"content\":\"<p>x</p>\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endpointRequiresEditOrSystemAdminPermission() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of("plans.maxRounds", "5")));
            context.register(Config.class);
            context.refresh();
            var controller = context.getBean(EmailTemplateController.class);
            var tests = context.getBean(EmailTemplateTestService.class);
            var request = new EmailTemplateTestReq();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("ets"))));
            assertThrows(AccessDeniedException.class, () -> controller.test("template", request));
            verifyNoInteractions(tests);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("etsa"))));
            controller.test("template", request);
            verify(tests).test("template", request);
        }
    }
}
