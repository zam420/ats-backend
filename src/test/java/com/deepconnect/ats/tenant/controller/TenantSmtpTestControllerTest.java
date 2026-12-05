package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.tenant.dto.TenantSmtpTestReq;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TenantSmtpTestControllerTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean TenantSmtpTestService service() { return mock(TenantSmtpTestService.class); }
        @Bean TenantSmtpTestController controller(TenantSmtpTestService service) { return new TenantSmtpTestController(service); }
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void multipartEndpointsUseDraftFlagsAndFiles() throws Exception {
        var service = mock(TenantSmtpTestService.class);
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var mvc = MockMvcBuilders.standaloneSetup(new TenantSmtpTestController(service))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        var test = new MockMultipartFile("test", "test.json", "application/json",
                ("{\"account\":{\"host\":\"smtp.example.test\",\"port\":587,\"username\":\"sender@example.test\","
                + "\"security\":\"STARTTLS\",\"password\":\"secret\"},\"email_header_banner_enabled\":true,"
                + "\"email_footer_banner_enabled\":false,\"remove_email_footer_banner\":true}").getBytes(StandardCharsets.UTF_8));
        var header = new MockMultipartFile("emailHeaderBanner", "header.svg", "image/svg+xml", new byte[] {1});
        when(service.testForTenant(eq("tenant"), any(TenantSmtpTestReq.class), eq(header), isNull()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        when(service.testForCurrentBrand(any(TenantSmtpTestReq.class), eq(header), isNull()))
                .thenReturn(new TenantSmtpTestService.TestResult(true, null));
        mvc.perform(multipart("/api/tenant/tenant/smtp-test").file(test).file(header))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.sent").value(true));
        mvc.perform(multipart("/api/brand/smtp-test").file(test).file(header))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.sent").value(true));
        verify(service).testForTenant(eq("tenant"), argThat(req -> req.isEmailHeaderBannerEnabled()
                && !req.isEmailFooterBannerEnabled() && req.isRemoveEmailFooterBanner()), eq(header), isNull());
        verify(service).testForCurrentBrand(argThat(req -> req.isEmailHeaderBannerEnabled()
                && req.isRemoveEmailFooterBanner()), eq(header), isNull());
    }

    @Test
    void multipartEndpointsRequireTheirExistingEditPermissions() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var service = context.getBean(TenantSmtpTestService.class);
            var controller = context.getBean(TenantSmtpTestController.class);
            var request = new TenantSmtpTestReq();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("clns"))));
            assertThrows(AccessDeniedException.class, () -> controller.testTenantWithBanners("tenant", request, null, null));
            assertThrows(AccessDeniedException.class, () -> controller.testBrandWithBanners(request, null, null));
            verifyNoInteractions(service);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("clne"), new SimpleGrantedAuthority("clncure"))));
            controller.testTenantWithBanners("tenant", request, null, null);
            controller.testBrandWithBanners(request, null, null);
            verify(service).testForTenant("tenant", request, null, null);
            verify(service).testForCurrentBrand(request, null, null);
        }
    }
}
