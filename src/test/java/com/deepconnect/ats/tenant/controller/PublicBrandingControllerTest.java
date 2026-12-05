package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PublicBrandingControllerTest {
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final PublicBrandingController controller = new PublicBrandingController(tenants);

    private MockMvc mvc() {
        ReflectionTestUtils.setField(controller, "publicLogoBaseUrl", "https://example.com");
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        return MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void brandingIsAvailableRegardlessOfJobBoardState(boolean boardEnabled) throws Exception {
        var tenant = new Tenant();
        tenant.setName("Acme");
        tenant.setJobBoardEnabled(boardEnabled);
        tenant.setSubscriptionTier(SubscriptionTier.PLUS);
        tenant.setFaviconPath("12345678-1234-1234-1234-123456789abc.ico");
        tenant.setMenubarLogoPath("12345678-1234-1234-1234-123456789def.svg");
        tenant.setLoginSidebarPath("12345678-1234-1234-1234-123456789aaa.png");
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndType("acme", TenantType.CLIENT))
                .thenReturn(Optional.of(tenant));

        mvc().perform(get("/api/public/branding/acme"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.result.name").value("Acme"))
                .andExpect(jsonPath("$.result.favicon_url").value("https://example.com/api/public/tenant-logos/12345678-1234-1234-1234-123456789abc.ico"))
                .andExpect(jsonPath("$.result.menubar_logo_url").value("https://example.com/api/public/tenant-logos/12345678-1234-1234-1234-123456789def.svg"))
                .andExpect(jsonPath("$.result.login_sidebar_url").value("https://example.com/api/public/tenant-logos/12345678-1234-1234-1234-123456789aaa.png"));
    }

    @Test
    void coreTierDoesNotExposeAdvancedBranding() throws Exception {
        var tenant = new Tenant();
        tenant.setName("Acme");
        tenant.setSubscriptionTier(SubscriptionTier.CORE);
        tenant.setMenubarLogoPath("12345678-1234-1234-1234-123456789def.svg");
        tenant.setLoginSidebarPath("12345678-1234-1234-1234-123456789aaa.png");
        when(tenants.findByJobBoardPathAndDeactivatedFalseAndType("acme", TenantType.CLIENT))
                .thenReturn(Optional.of(tenant));

        mvc().perform(get("/api/public/branding/acme"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.menubar_logo_url").doesNotExist())
                .andExpect(jsonPath("$.result.login_sidebar_url").doesNotExist());
    }

    @Test
    void unknownOrIneligibleTenantIsNotFound() throws Exception {
        mvc().perform(get("/api/public/branding/missing"))
                .andExpect(status().isNotFound());
        verify(tenants).findByJobBoardPathAndDeactivatedFalseAndType("missing", TenantType.CLIENT);
    }
}
