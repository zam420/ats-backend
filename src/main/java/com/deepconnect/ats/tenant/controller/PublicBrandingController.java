package com.deepconnect.ats.tenant.controller;
import java.util.Set;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.controller.PublicBrandingController.Branding;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantLogoStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/branding")
@RequiredArgsConstructor
public class PublicBrandingController {
    private final TenantRepository tenants;

    @Value("${ats.logo.public-base-url:}")
    private String publicLogoBaseUrl;

    public record Branding(String name, String faviconUrl, String menubarLogoUrl, String loginSidebarUrl) {}

    @GetMapping("/{path}")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResult<Branding>> branding(@PathVariable String path) {
        return tenants.findByJobBoardPathAndDeactivatedFalseAndTypeIn(path, Set.of(TenantType.CLIENT, TenantType.OWNER))
                .map(tenant -> {
                    boolean advanced = tenant.getSubscriptionTier() != SubscriptionTier.CORE;
                    Branding branding = new Branding(tenant.getName(),
                            TenantLogoStorage.publicUrl(tenant.getFaviconPath(), publicLogoBaseUrl),
                            advanced ? TenantLogoStorage.publicUrl(tenant.getMenubarLogoPath(), publicLogoBaseUrl) : null,
                            advanced ? TenantLogoStorage.publicUrl(tenant.getLoginSidebarPath(), publicLogoBaseUrl) : null);
                    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResult.success(branding));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
