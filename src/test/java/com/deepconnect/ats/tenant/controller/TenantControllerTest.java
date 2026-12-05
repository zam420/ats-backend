package com.deepconnect.ats.tenant.controller;

import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TenantControllerTest {
    @TempDir Path tempDir;
    private TenantService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(TenantService.class);
        ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        mvc = MockMvcBuilders.standaloneSetup(new TenantController(service))
                .setMessageConverters(new ByteArrayHttpMessageConverter(), new MappingJackson2HttpMessageConverter(mapper)).build();
    }

    @Test
    void sidebarBrandingReturnsOnlyBrandMetadataWithoutCaching() throws Exception {
        when(service.findCurrentSidebarBranding(any())).thenReturn(
                new TenantService.SidebarBranding(SubscriptionTier.PLUS, "/logo", "/favicon"));
        mvc.perform(get("/api/tenant/current/sidebar-branding"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.result.subscription_tier").value("PLUS"))
                .andExpect(jsonPath("$.result.header_logo_url").value("/logo"))
                .andExpect(jsonPath("$.result.favicon_url").value("/favicon"))
                .andExpect(jsonPath("$.result.smtp_accounts").doesNotExist());
    }

    @Test
    void existingJsonCreateRemainsSupported() throws Exception {
        when(service.create(any(TenantReq.class))).thenReturn("tenant-id");
        mvc.perform(post("/api/tenant/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Example\",\"description\":\"Description\",\"job_board_path\":\"example-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.id", is("tenant-id")));
        verify(service).create(argThat(req -> req.getName().equals("Example") && req.getDescription().equals("Description") && req.getJobBoardPath().equals("example-123")));
    }

    @Test
    void multipartCreateMapsJsonAndOptionalLogo() throws Exception {
        when(service.create(any(TenantReq.class), any(), any(), any(), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json",
                "{\"name\":\"Example\",\"description\":\"Description\",\"job_board_path\":\"example-123\"}".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile logo = new MockMultipartFile("logo", "logo.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile header = new MockMultipartFile("headerLogo", "header.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile banner = new MockMultipartFile("banner", "banner.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/tenant/create").file(tenant).file(logo).file(header).file(banner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.id", is("tenant-id")));
        verify(service).create(argThat(req -> req.getName().equals("Example") && req.getDescription().equals("Description") && req.getJobBoardPath().equals("example-123")), any(), any(), any(), isNull(), isNull(), isNull());
    }

    @Test
    void multipartUpdateWithoutLogoPreservesExistingLogo() throws Exception {
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json",
                "{\"id\":\"tenant-id\",\"name\":\"Example\",\"job_board_path\":\"example\"}".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/tenant/update").file(tenant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.id", is("tenant-id")));
        verify(service).update(argThat(req -> req.getId().equals("tenant-id")), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void multipartUpdateMapsAdvancedImageRemovalFlags() throws Exception {
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json",
                "{\"id\":\"tenant-id\",\"name\":\"Example\",\"customize_sidebar\":false,\"remove_favicon\":true,\"remove_menubar_logo\":true,\"remove_login_sidebar\":true}".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/tenant/update").file(tenant)).andExpect(status().isOk());
        verify(service).update(argThat(req -> Boolean.FALSE.equals(req.getCustomizeSidebar()) && req.isRemoveFavicon()
                        && req.isRemoveMenubarLogo() && req.isRemoveLoginSidebar()),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void multipartUpdateMapsMenubarLogo() throws Exception {
        MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json",
                "{\"id\":\"tenant-id\",\"name\":\"Example\"}".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile logo = new MockMultipartFile("menubarLogo", "logo.svg", "image/svg+xml",
                "<svg/>".getBytes(StandardCharsets.UTF_8));
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), any(), isNull(), isNull()))
                .thenReturn("tenant-id");
        mvc.perform(multipart("/api/tenant/update").file(tenant).file(logo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.id").value("tenant-id"));
        verify(service).update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), eq(logo), isNull(), isNull());
    }

    @Test
    void multipartUpdateMapsEmailBanners() throws Exception {
        MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json",
                "{\"id\":\"tenant-id\",\"name\":\"Example\",\"email_header_banner_enabled\":true,\"email_footer_banner_enabled\":true}".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile header = new MockMultipartFile("emailHeaderBanner", "header.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile footer = new MockMultipartFile("emailFooterBanner", "footer.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8));
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq(header), eq(footer))).thenReturn("tenant-id");
        mvc.perform(multipart("/api/tenant/update").file(tenant).file(header).file(footer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.id").value("tenant-id"));
        verify(service).update(argThat(req -> Boolean.TRUE.equals(req.getEmailHeaderBannerEnabled())
                && Boolean.TRUE.equals(req.getEmailFooterBannerEnabled())), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq(header), eq(footer));
    }

    @Test
    void jobBoardPathValidationAppliesToJsonAndMultipart() throws Exception {
        when(service.create(any(TenantReq.class))).thenReturn("tenant-id");
        when(service.update(any(TenantReq.class))).thenReturn("tenant-id");
        when(service.create(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        when(service.update(any(TenantReq.class), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull())).thenReturn("tenant-id");
        for (String value : new String[] { "a-1", "a".repeat(50) }) {
            String json = "{\"id\":\"tenant-id\",\"name\":\"Example\",\"job_board_path\":\"" + value + "\"}";
            MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json", json.getBytes(StandardCharsets.UTF_8));
            mvc.perform(post("/api/tenant/create").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk());
            mvc.perform(post("/api/tenant/update").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk());
            mvc.perform(multipart("/api/tenant/create").file(tenant)).andExpect(status().isOk());
            mvc.perform(multipart("/api/tenant/update").file(tenant)).andExpect(status().isOk());
        }
        for (String value : new String[] { "", "a", "ab", "Upper", "a_b", "a/b", "a b", "a".repeat(51), "jobs", "login", "settings" }) {
            String json = "{\"id\":\"tenant-id\",\"name\":\"Example\",\"job_board_path\":\"" + value + "\"}";
            mvc.perform(post("/api/tenant/create").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/tenant/update").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
            MockMultipartFile tenant = new MockMultipartFile("tenant", "blob", "application/json", json.getBytes(StandardCharsets.UTF_8));
            mvc.perform(multipart("/api/tenant/create").file(tenant)).andExpect(status().isBadRequest());
            mvc.perform(multipart("/api/tenant/update").file(tenant)).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/tenant/create").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Example\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void smtpSettingsAreValidatedForCreateAndUpdate() throws Exception {
        when(service.create(any(TenantReq.class))).thenReturn("tenant-id");
        when(service.update(any(TenantReq.class))).thenReturn("tenant-id");
        String smtp = "\"smtp_accounts\":[{\"host\":\"smtp.example.test\",\"port\":587,\"username\":\"user@example.test\",\"security\":\"STARTTLS\",\"password\":\"secret\"}]";
        for (String endpoint : new String[] { "create", "update" }) {
            String json = "{\"name\":\"Example\"," + smtp + "}";
            mvc.perform(post("/api/tenant/" + endpoint).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isOk());
            for (String invalid : new String[] {
                    smtp.replace("\"port\":587", "\"port\":0"),
                    smtp.replace("\"port\":587", "\"port\":65536"),
                    smtp.replace("user@example.test", "invalid-email"),
                    smtp.replace("STARTTLS", "invalid"),
                    smtp.replace("smtp.example.test", "")
            }) {
                mvc.perform(post("/api/tenant/" + endpoint).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Example\"," + invalid + "}"))
                        .andExpect(status().isBadRequest());
            }
        }
    }

    @Test
    void currentLogoUsesPrivateRevalidatingCacheAndUpdatesEtag() throws Exception {
        Path logo = tempDir.resolve("logo.svg");
        byte[] first = "<svg>first</svg>".getBytes(StandardCharsets.UTF_8);
        Files.write(logo, first);
        when(service.findCurrentLogo()).thenReturn(logo);

        var response = mvc.perform(get("/api/tenant/current/logo"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/svg+xml"))
                .andExpect(content().bytes(first))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache, must-revalidate, private"))
                .andExpect(header().string(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andReturn().getResponse();
        String etag = response.getHeader(HttpHeaders.ETAG);
        assertNotNull(etag);

        mvc.perform(get("/api/tenant/current/logo").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified())
                .andExpect(content().string(""))
                .andExpect(header().string(HttpHeaders.ETAG, etag));
        Files.writeString(logo, "<svg>changed</svg>");
        mvc.perform(get("/api/tenant/current/logo").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isOk())
                .andExpect(content().string("<svg>changed</svg>"));
        verify(service, times(3)).findCurrentLogo();
    }
}
