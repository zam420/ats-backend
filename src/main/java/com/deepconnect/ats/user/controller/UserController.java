package com.deepconnect.ats.user.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Value;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.dto.RolesPermissionsPair;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.dto.EnumsExtendedRes;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.common.constant.enums.UserType;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.user.dto.LockUserReq;
import com.deepconnect.ats.user.dto.UnlockUserReq;
import com.deepconnect.ats.user.dto.UpdateUserReq;
import com.deepconnect.ats.user.dto.UserInfoRsp;
import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.service.UserService;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.user.dto.UserRes;
import com.deepconnect.ats.user.dto.UserSearchQuery;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserServiceV2 userServiceV2;  
    private final TenantService tenantService;

    @Value("${jwt.authoritiesRolePrefix}")
    private String authoritiesRolePrefix;
    @Value("${ats.logo.public-base-url:}")
    private String publicLogoBaseUrl;

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/filters")
    public ApiResult<List<EnumsExtendedRes>> getFilters() throws Exception {
        return ApiResult.success(userServiceV2.getFilters());
    }
    
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/")
    public ApiResult<UserInfoRsp> getUserInfo() {
        LoggedInUserDetails userDetails = AuthService.getLoggedInUser();
        if (userDetails == null) {
            return ApiResult.fail(ApiResult.UNAUTHORIZED_CODE, "Unauthorized");
        }
        User user = userService.getById(userDetails.getUserId());
        UserInfoRsp rsp = UserInfoRsp.from(user);
        RolesPermissionsPair rolesPermissionsPair = userDetails.getRolePermissionsCodes(authoritiesRolePrefix);
        rsp.setRoles(rolesPermissionsPair.roleCodes());
        rsp.setPermissions(rolesPermissionsPair.permissionCodes());
        boolean candidate = UserType.CANDIDATE.getValue().equals(user.getType())
                || rolesPermissionsPair.roleCodes().contains(authoritiesRolePrefix + RoleType.CANDIDATE.getRoleCode());
        rsp.setCandidate(candidate);
        if (!candidate) {
            TenantService.UserBranding branding = tenantService.findCurrentUserBranding(publicLogoBaseUrl);
            rsp.setPath(branding.path());
            rsp.setJobBoardEnabled(branding.jobBoardEnabled());
            rsp.setSidebarBranding(branding.sidebarBranding());
        }
        rsp.setNotifications(userService.getNotifications(userDetails.getUserId(), false));
        rsp.setTasks(userService.getNotifications(userDetails.getUserId(), true));
        return ApiResult.success(rsp);
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/listUserByRole")
    public ApiResult<List<UserSummaryRes>> listUserByRole(@RequestParam String role) {
        return ApiResult.success(userService.listByRole(role));
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/active")
    public ApiResult<List<UserSummaryRes>> findActiveUsersForTenant() {
        return ApiResult.success(userServiceV2.findActiveUsersForTenant());
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/list/all")
    public ApiResult<AtsPageRsp<UserRes>> list(UserSearchQuery query,
            @RequestParam(name = "tenantId", required = false) String tenantId) {
        return ApiResult.success(userServiceV2.findAll(query, tenantId, null));
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/list/inactive")
    public ApiResult<AtsPageRsp<UserRes>> findInactive(UserSearchQuery query,
            @RequestParam(name = "tenantId", required = false) String tenantId) {
        return ApiResult.success(userServiceV2.findAll(query, tenantId, 1));
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/list/active")
    public ApiResult<AtsPageRsp<UserRes>> findActive(UserSearchQuery query,
            @RequestParam(name = "tenantId", required = false) String tenantId) {
        return ApiResult.success(userServiceV2.findAll(query, tenantId, 0));
    }

    @PreAuthorize("hasAuthority('aus')")
    @GetMapping("/list/locked")
    public ApiResult<AtsPageRsp<UserRes>> findLocked(UserSearchQuery query,
            @RequestParam(name = "tenantId", required = false) String tenantId) {
        return ApiResult.success(userServiceV2.findLocked(query, tenantId));
    }

    @PreAuthorize("hasAuthority('ue')")
    @PostMapping("/update")
    public ApiResult<Map<String, String>> update(@RequestBody @Valid UpdateUserReq req) {
        String publicId = userServiceV2.update(req);
        return ApiResult.success(Collections.singletonMap("id", publicId));
    }

    @PreAuthorize("hasAuthority('ue')")
    @PostMapping("/lock")
    public ApiResult<Boolean> lockUser(@RequestBody @Valid LockUserReq req) {
        userServiceV2.lockUser(req);
        return ApiResult.success(true);
    }

    @PreAuthorize("hasAuthority('ue')")
    @PostMapping("/unlock")
    public ApiResult<Boolean> unlockUser(@RequestBody @Valid UnlockUserReq req) {
        userServiceV2.unlockUser(req);
        return ApiResult.success(true);
    }

    // @PreAuthorize("isAuthenticated()")
    // @PostMapping("/removeAllNotifications")
    // public ApiResult<Boolean> removeAllNotifications() {
    //     Long userId = AuthService.getLoggedInUserId();
    //     if (userId != null) {
    //         userService.removeAllNotifications(userId);
    //     }
    //     return ApiResult.success(true);
    // }

    // @PreAuthorize("@notificationAccess.canAccess(#body)")
    // @PostMapping("/removeNotification")
    // public ApiResult<Boolean> removeNotification(@RequestBody Map<String, Object> body) {
    //     Object idObj = body.get("id");
    //     if (idObj != null) {
    //         Long id = Long.valueOf(idObj.toString());
    //         userService.removeNotificationById(id);
    //     }
    //     return ApiResult.success(true);
    // }

    // @PreAuthorize("hasAnyRole('sa','hrd','proa','hrr','hrrc')")
    // @GetMapping("/listInnerUser")
    // public ApiResult<List<UserSummary>> listInnerUser() {
    //     return ApiResult.success(userService.listActiveUsers());
    // }

    // @PreAuthorize("isAuthenticated()")
    // @PostMapping("/saveUserSettings")
    // public ApiResult<Boolean> saveUserSettings(@RequestBody Map<String, Object> body) {
    //     Long userId = AuthService.getLoggedInUserId();
    //     if (userId == null) {
    //         return ApiResult.fail(ApiResult.UNAUTHORIZED_CODE, "Unauthorized");
    //     }
    //     Integer type = (Integer) body.get("type");
    //     @SuppressWarnings("unchecked")
    //     Map<String, Object> settings = (Map<String, Object>) body.get("settings");
    //     userService.saveUserSettings(userId, type, settings);
    //     return ApiResult.success(true);
    // }

    // @PreAuthorize("isAuthenticated()")
    // @GetMapping("/getUserSettings")
    // public ApiResult<Map<String, Object>> getUserSettings(@RequestParam Integer type) {
    //     Long userId = AuthService.getLoggedInUserId();
    //     if (userId == null) {
    //         return ApiResult.fail(ApiResult.UNAUTHORIZED_CODE, "Unauthorized");
    //     }
    //     return ApiResult.success(userService.getUserSettings(userId, type));
    // }
}
