package com.deepconnect.ats.department.controller;

import com.deepconnect.ats.department.service.DepartmentService;
import com.deepconnect.ats.tenant.dto.TenantDetailsRes;
import com.deepconnect.ats.tenant.service.TenantService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DepartmentBrandControllerTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean DepartmentService departments() { return mock(DepartmentService.class); }
        @Bean TenantService tenants() { return mock(TenantService.class); }
        @Bean DepartmentController controller(DepartmentService departments, TenantService tenants) {
            return new DepartmentController(departments, tenants);
        }
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void brandRequiresDepartmentSearchPermissionAndReturnsOnlyName() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var tenants = context.getBean(TenantService.class);
            var controller = context.getBean(DepartmentController.class);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("dptm"))));
            assertThrows(AccessDeniedException.class, controller::brand);
            verifyNoInteractions(tenants);

            var tenant = new TenantDetailsRes();
            tenant.setName("Acme");
            tenant.setDescription("not exposed");
            when(tenants.findCurrent()).thenReturn(tenant);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority("dpts"))));
            var mvc = MockMvcBuilders.standaloneSetup(controller).build();
            mvc.perform(get("/api/department/brand"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.name").value("Acme"))
                    .andExpect(jsonPath("$.result.description").doesNotExist());
        }
    }
}
