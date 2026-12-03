package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.service.TenantService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType.HEADER;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BrandSetupSecurityTest {
    @TempDir Path tempDir;

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean TenantService tenantService() { return mock(TenantService.class); }
        @Bean BrandController brandController(TenantService service) { return new BrandController(service); }
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void brandEndpointsRequireCurrentTenantEditPermission() throws Exception {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(Config.class)) {
            TenantService service = context.getBean(TenantService.class);
            BrandController controller = context.getBean(BrandController.class);
            TenantReq req = new TenantReq();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("clne"), new SimpleGrantedAuthority("clns"),
                            new SimpleGrantedAuthority("clncur"))));
            assertThrows(AccessDeniedException.class, controller::currentBrand);
            assertThrows(AccessDeniedException.class, () -> controller.updateCurrentBrand(req, null, null, null));
            assertThrows(AccessDeniedException.class, () -> controller.currentBrandImage("header-logo"));
            verifyNoInteractions(service);

            Path logo = tempDir.resolve("header.png");
            Files.write(logo, new byte[] {1, 2, 3});
            when(service.findCurrentBrandImage(HEADER)).thenReturn(logo);
            when(service.update(req, null, null, null)).thenReturn("tenant-id");
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("clncure"))));
            assertEquals("no-store", controller.currentBrand().getHeaders().getCacheControl());
            assertEquals("tenant-id", controller.updateCurrentBrand(req, null, null, null).getResult().get("id"));
            assertEquals("no-store", controller.currentBrandImage("header-logo").getHeaders().getCacheControl());
            verify(service).findCurrentBrand();
            verify(service).findCurrentBrandImage(HEADER);
            verify(service).update(req, null, null, null);
        }
    }

    @Test
    void brandEndpointsUseNewPaths() throws Exception {
        TenantService service = mock(TenantService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new BrandController(service)).build();
        Path logo = tempDir.resolve("header.png");
        Files.write(logo, new byte[] {1, 2, 3});
        when(service.findCurrentBrandImage(HEADER)).thenReturn(logo);
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        MockMultipartFile tenant = new MockMultipartFile("tenant", "tenant.json", "application/json",
                "{\"id\":\"tenant-id\",\"name\":\"Example\"}".getBytes(StandardCharsets.UTF_8));

        mvc.perform(get("/api/brand")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        mvc.perform(multipart("/api/brand").file(tenant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.id").value("tenant-id"));
        mvc.perform(get("/api/brand/image/header-logo")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/api/brand/image/unknown")).andExpect(status().isNotFound());
        mvc.perform(get("/api/tenant/current/brand")).andExpect(status().isNotFound());
    }
}
