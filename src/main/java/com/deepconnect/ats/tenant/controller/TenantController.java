package com.deepconnect.ats.tenant.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.tenant.dto.TenantDetailsRes;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.dto.TenantRes;
import com.deepconnect.ats.tenant.dto.TenantResBase;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@RestController
@RequestMapping("/api/tenant")
@RequiredArgsConstructor
@Validated // 1. Required at the class level for path variable/request param validation
public class TenantController {

    private final TenantService tenantService;

    @Value("${ats.logo.public-base-url:}")
    private String publicLogoBaseUrl;

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/current/sidebar-branding")
    public ResponseEntity<ApiResult<TenantService.SidebarBranding>> currentSidebarBranding() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(tenantService.findCurrentSidebarBranding(publicLogoBaseUrl)));
    }

    @PreAuthorize("hasAuthority('clnc')")
    @PostMapping(value = "/create", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResult<Map<String, String>> create(@RequestBody @Valid TenantReq req) {
        return ApiResult.success(Collections.singletonMap("id", tenantService.create(req)));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping(value = "/update", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResult<Map<String, String>> update(@RequestBody @Valid TenantReq req) {
        return ApiResult.success(Collections.singletonMap("id", tenantService.update(req)));
    }

    @PreAuthorize("hasAuthority('clnc')")
    @PostMapping(value = "/create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<Map<String, String>> createWithLogo(@RequestPart("tenant") @Valid TenantReq req,
            @RequestPart(value = "logo", required = false) MultipartFile logo,
            @RequestPart(value = "headerLogo", required = false) MultipartFile headerLogo,
            @RequestPart(value = "banner", required = false) MultipartFile banner,
            @RequestPart(value = "favicon", required = false) MultipartFile favicon,
            @RequestPart(value = "loginSidebar", required = false) MultipartFile sidebar,
            @RequestPart(value = "menubarLogo", required = false) MultipartFile menubarLogo) {
        return ApiResult.success(Collections.singletonMap("id", tenantService.create(req, logo, headerLogo, banner, favicon, sidebar, menubarLogo)));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping(value = "/update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<Map<String, String>> updateWithLogo(@RequestPart("tenant") @Valid TenantReq req,
            @RequestPart(value = "logo", required = false) MultipartFile logo,
            @RequestPart(value = "headerLogo", required = false) MultipartFile headerLogo,
            @RequestPart(value = "banner", required = false) MultipartFile banner,
            @RequestPart(value = "favicon", required = false) MultipartFile favicon,
            @RequestPart(value = "loginSidebar", required = false) MultipartFile sidebar,
            @RequestPart(value = "menubarLogo", required = false) MultipartFile menubarLogo,
            @RequestPart(value = "emailHeaderBanner", required = false) MultipartFile emailHeaderBanner,
            @RequestPart(value = "emailFooterBanner", required = false) MultipartFile emailFooterBanner) {
        return ApiResult.success(Collections.singletonMap("id", tenantService.update(req, logo, headerLogo, banner, favicon, sidebar, menubarLogo, emailHeaderBanner, emailFooterBanner)));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/menubar-logo")
    public ResponseEntity<FileSystemResource> menubarLogo(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.MENUBAR));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/favicon")
    public ResponseEntity<FileSystemResource> favicon(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.FAVICON));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/login-sidebar")
    public ResponseEntity<FileSystemResource> loginSidebar(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.LOGIN_SIDEBAR));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/logo")
    public ResponseEntity<FileSystemResource> logo(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findLogoByDeactivatedFalseAndPublicId(id));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/header-logo")
    public ResponseEntity<FileSystemResource> headerLogo(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.HEADER));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/banner")
    public ResponseEntity<FileSystemResource> banner(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.BANNER));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/email-header-banner")
    public ResponseEntity<FileSystemResource> emailHeaderBanner(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.EMAIL_HEADER_BANNER));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}/email-footer-banner")
    public ResponseEntity<FileSystemResource> emailFooterBanner(@PathVariable @NotBlank String id) {
        return TenantImageResponse.of(tenantService.findImageByDeactivatedFalseAndPublicId(id, ImageType.EMAIL_FOOTER_BANNER));
    }

    @PreAuthorize("hasAuthority('clne')")
    @PostMapping("/deactivate/{id}")
    public ApiResult<Boolean> deactivate(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}") String id) {
        tenantService.deactivate(id);
        return ApiResult.success(true);
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/all")
    public ApiResult<AtsPageRsp<TenantRes>> findAll(AtsPageQuery query) {
        return ApiResult.success(tenantService.findAll(query));
    }

    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/{id}")
    public ApiResult<TenantDetailsRes> findById(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}")String id) {
        return ApiResult.success(tenantService.findByDeactivatedFalseAndPublicId(id));
    }

    @PreAuthorize("hasAuthority('clncur')")
    @GetMapping("/current/logo")
    public ResponseEntity<byte[]> currentLogo() throws IOException, NoSuchAlgorithmException {
        Path path = tenantService.findCurrentLogo();
        byte[] content = Files.readAllBytes(path);
        String fileName = path.getFileName().toString();
        MediaType type = fileName.endsWith(".svg") ? MediaType.parseMediaType("image/svg+xml")
                : fileName.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                .varyBy(HttpHeaders.AUTHORIZATION)
                .eTag(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)))
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header("X-Content-Type-Options", "nosniff")
                .body(content);
    }

    /**
     * Get all interview plans for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @param query
     * @return
     */
    @PreAuthorize("hasAuthority('clns')")
    @GetMapping("/list")
    public ApiResult<List<TenantResBase>> findAllAsList() {
        return ApiResult.success(tenantService.findAllAsList());
    }

}
