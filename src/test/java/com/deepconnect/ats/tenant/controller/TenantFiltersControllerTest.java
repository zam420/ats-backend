package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.common.service.LocalizationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TenantFiltersControllerTest {
    @Test
    void filtersReturnStableCodesAndLocalizedLabels() throws Exception {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("localization/enums/enums");
        messages.setDefaultEncoding("UTF-8");
        var controller = new TenantFiltersController(new EnumsResService(new LocalizationService(messages)));
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        mvc.perform(get("/api/tenant/filters").header("Accept-Language", "fr-FR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.subscription_tiers[0].code").value("CORE"))
                .andExpect(jsonPath("$.result.subscription_tiers[0].description").value("Abonnement Core"))
                .andExpect(jsonPath("$.result.smtp_security_types[2].code").value("NONE"))
                .andExpect(jsonPath("$.result.smtp_security_types[2].name").value("Aucune"));
    }
}
