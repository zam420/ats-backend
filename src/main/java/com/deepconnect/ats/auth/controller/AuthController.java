package com.deepconnect.ats.auth.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.auth.dto.AcceptInvitationReq;
import com.deepconnect.ats.auth.dto.ActivationReq;
import com.deepconnect.ats.auth.dto.ForgotPasswordReq;
import com.deepconnect.ats.auth.dto.InvitationTokenReq;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoginGoogleReq;
import com.deepconnect.ats.auth.dto.LoginReq;
import com.deepconnect.ats.auth.dto.RegisterReq;
import com.deepconnect.ats.auth.dto.ResetPasswordReq;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.RegisterCandidateService;
import com.deepconnect.ats.auth.service.RegisterTenantUserService;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.tenant.service.TenantService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserServiceV2 userService;
    private final AuthService authService;
    private final RegisterTenantUserService invitationService;
    private final RegisterCandidateService registerCandidateService;
    private final TenantService tenantService;

    @PreAuthorize("hasAuthority('uc')")
    @PostMapping("/invite")
    public ApiResult<Boolean> invite(@RequestBody @Valid InviteUserReq request) {
        invitationService.invite(request);
        return ApiResult.success(true);
    }

    @PreAuthorize("hasAuthority('uc')")
    @PostMapping("/invite/{userPublicId}/resend")
    public ApiResult<Boolean> resendInvitation(@PathVariable String userPublicId) {
        invitationService.resend(userPublicId);
        return ApiResult.success(true);
    }

    @PostMapping("/invitation/validate")
    public ApiResult<String> validateInvitation(@RequestBody @Valid InvitationTokenReq request) {
        return ApiResult.success(invitationService.validateInvitation(request));
    }

    @PostMapping("/invitation/accept")
    public ApiResult<Boolean> acceptInvitation(@RequestBody @Valid AcceptInvitationReq request) {
        invitationService.acceptInvitation(request);
        return ApiResult.success(true);
    }

    @PostMapping({"/register", "/register/{jobBoardPath}"})
    public ResponseEntity<?> register(@RequestBody @Valid RegisterReq request,
            @PathVariable(name = "jobBoardPath", required = false) String jobBoardPath) {
        registerCandidateService.register(request, jobBoardPath);
        return authService.login(new LoginReq(request.getEmail(), request.getPassword()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginReq request) {
        return authService.login(request);
    }

    @PostMapping("/logingoogle")
    public ResponseEntity<?> loginGoogle(@RequestBody LoginGoogleReq request) {
        return authService.loginGoogle(request);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(@CookieValue(name = "refresh_token", required = false) String refreshToken) {
        return authService.refreshToken(refreshToken);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@CookieValue(name = "refresh_token", required = false) String refreshToken) {
        return authService.logout(refreshToken);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/tenant-login-path")
    public ResponseEntity<ApiResult<String>> tenantLoginPath() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResult.success(tenantService.findCurrentJobBoardPath()));
    }

    @PostMapping({"/forgotPassword", "/forgotPassword/{jobBoardPath}"})
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordReq request,
            @PathVariable(name = "jobBoardPath", required = false) String jobBoardPath) {
        userService.forgotPassword(request, jobBoardPath);
        return ResponseEntity.ok("");
    }

    @PostMapping("/resetPassword")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordReq request) {
        userService.resetPassword(request);
        return ResponseEntity.ok("");
    }

    @PostMapping("/activate")
    public ResponseEntity<?> activateAccount(@RequestBody ActivationReq request) {
        registerCandidateService.activate(request);
        return ResponseEntity.ok("");
    }

}
