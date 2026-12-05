package com.deepconnect.ats.tenant.controller;

import java.util.Collections;
import java.util.Map;

import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.dto.TenantDetailsRes;
import com.deepconnect.ats.tenant.dto.TenantReq;
import com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType;
import com.deepconnect.ats.tenant.service.TenantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/brand")
@RequiredArgsConstructor
public class BrandController {
    private final TenantService tenantService;

    @PreAuthorize("hasAuthority('clncure')")
    @GetMapping
    public ResponseEntity<ApiResult<TenantDetailsRes>> currentBrand() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(tenantService.findCurrentBrand()));
    }

    @PreAuthorize("hasAuthority('clncure')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResult<Map<String, String>> updateCurrentBrand(@RequestPart("tenant") @Valid TenantReq req,
            @RequestPart(value = "logo", required = false) MultipartFile logo,
            @RequestPart(value = "headerLogo", required = false) MultipartFile headerLogo,
            @RequestPart(value = "banner", required = false) MultipartFile banner,
            @RequestPart(value = "favicon", required = false) MultipartFile favicon,
            @RequestPart(value = "loginSidebar", required = false) MultipartFile sidebar,
            @RequestPart(value = "menubarLogo", required = false) MultipartFile menubarLogo,
            @RequestPart(value = "emailHeaderBanner", required = false) MultipartFile emailHeaderBanner,
            @RequestPart(value = "emailFooterBanner", required = false) MultipartFile emailFooterBanner) {
        return ApiResult.success(Collections.singletonMap("id", tenantService.updateCurrentBrand(req, logo, headerLogo, banner, favicon, sidebar, menubarLogo, emailHeaderBanner, emailFooterBanner)));
    }

    @PreAuthorize("hasAuthority('clncure')")
    @GetMapping("/image/{image}")
    public ResponseEntity<FileSystemResource> currentBrandImage(@PathVariable String image) {
        ImageType type = switch (image) {
            case "logo" -> ImageType.JOB_POSTING;
            case "header-logo" -> ImageType.HEADER;
            case "menubar-logo" -> ImageType.MENUBAR;
            case "banner" -> ImageType.BANNER;
            case "email-header-banner" -> ImageType.EMAIL_HEADER_BANNER;
            case "email-footer-banner" -> ImageType.EMAIL_FOOTER_BANNER;
            case "favicon" -> ImageType.FAVICON;
            case "login-sidebar" -> ImageType.LOGIN_SIDEBAR;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        ResponseEntity<FileSystemResource> response = TenantImageResponse.of(tenantService.findCurrentBrandImage(type));
        return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders())
                .cacheControl(CacheControl.noStore()).body(response.getBody());
    }
}
