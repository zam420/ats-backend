package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.env.MapPropertySource;

import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.controller.AuthController;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.RegisterCandidateService;
import com.deepconnect.ats.auth.service.RegisterTenantUserService;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.model.Role;
import com.deepconnect.ats.tenant.controller.TenantController;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import com.deepconnect.ats.user.controller.UserController;
import com.deepconnect.ats.user.dto.LockUserReq;
import com.deepconnect.ats.user.dto.UnlockUserReq;
import com.deepconnect.ats.user.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

class UserManagementSecurityTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean UserService users() { return mock(UserService.class); }
        @Bean UserServiceV2 usersV2() { return mock(UserServiceV2.class); }
        @Bean RegisterTenantUserService invitations() { return mock(RegisterTenantUserService.class); }
        @Bean RegisterCandidateService registerCandidateService() { return mock(RegisterCandidateService.class); }
        @Bean AuthService auth() { return mock(AuthService.class); }
        @Bean TenantService tenants() { return mock(TenantService.class); }
        @Bean UserController controller(UserService users, UserServiceV2 usersV2, TenantService tenants) {
            return new UserController(users, usersV2, tenants);
        }
        @Bean AuthController authController(UserServiceV2 usersV2, AuthService auth, RegisterTenantUserService invitations, RegisterCandidateService registerCandidateService, TenantService tenants) {
            return new AuthController(usersV2, auth, invitations, registerCandidateService, tenants);
        }
        @Bean TenantController tenantController(TenantService tenants) { return new TenantController(tenants); }
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void onlyAdminRolesCanInviteResendOrEdit() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    java.util.Map.of("account.activationCodeLength", "8", "jwt.authoritiesRolePrefix", "ROLE_",
                            "jwt.refreshExpirationMs", "60000", "auth.refreshCookieName", "refresh_token")));
            context.register(Config.class);
            context.refresh();
            var controller = context.getBean(UserController.class);
            var authController = context.getBean(AuthController.class);
            var tenantController = context.getBean(TenantController.class);
            var request = new InviteUserReq("Jane", "Doe", "jane@example.com", RoleType.RECRUITER, null);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))));
            assertThrows(AccessDeniedException.class, () -> authController.invite(request));
            assertThrows(AccessDeniedException.class, () -> authController.resendInvitation("user"));
            assertThrows(AccessDeniedException.class, () -> controller.update(null));
            assertThrows(AccessDeniedException.class, () -> controller.lockUser(new LockUserReq("user", null)));
            assertThrows(AccessDeniedException.class, () -> controller.unlockUser(new UnlockUserReq("user")));
            assertThrows(AccessDeniedException.class, () -> controller.findLocked(null, null));
            assertThrows(AccessDeniedException.class, tenantController::findAllAsList);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("ROLE_hra"))));
            authController.invite(request);
            authController.resendInvitation("user");
            controller.lockUser(new LockUserReq("user", null));
            controller.unlockUser(new UnlockUserReq("user"));
            controller.findLocked(null, null);
            verify(context.getBean(UserServiceV2.class)).lockUser(new LockUserReq("user", null));
            verify(context.getBean(UserServiceV2.class)).unlockUser(new UnlockUserReq("user"));
            verify(context.getBean(UserServiceV2.class)).findLocked(null, null);
            verify(context.getBean(RegisterTenantUserService.class)).invite(request);
            verify(context.getBean(RegisterTenantUserService.class)).resend("user");
            assertThrows(AccessDeniedException.class, tenantController::findAllAsList);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("clns"))));
            tenantController.findAllAsList();
            verify(context.getBean(TenantService.class)).findAllAsList();
        }

    }

    @Test
    void tenantLoginPathRequiresAuthenticationButNotTenantAdminPermission() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    java.util.Map.of("account.activationCodeLength", "8", "jwt.authoritiesRolePrefix", "ROLE_",
                            "jwt.refreshExpirationMs", "60000", "auth.refreshCookieName", "refresh_token")));
            context.register(Config.class);
            context.refresh();
            var controller = context.getBean(AuthController.class);
            assertThrows(AuthenticationCredentialsNotFoundException.class, controller::tenantLoginPath);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "user", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))));
            when(context.getBean(TenantService.class).findCurrentJobBoardPath()).thenReturn("own-board");
            var response = controller.tenantLoginPath();
            assertEquals("own-board", response.getBody().getResult());
            assertEquals("no-store", response.getHeaders().getCacheControl());
            verify(context.getBean(TenantService.class)).findCurrentJobBoardPath();
        }
    }

    @Test
    void userInfoIncludesBrandingForStaffButNotCandidates() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    java.util.Map.of("account.activationCodeLength", "8", "jwt.authoritiesRolePrefix", "ROLE_",
                            "jwt.refreshExpirationMs", "60000", "auth.refreshCookieName", "refresh_token")));
            context.register(Config.class);
            context.refresh();
            var controller = context.getBean(UserController.class);
            var users = context.getBean(UserService.class);
            var tenants = context.getBean(TenantService.class);
            var user = new User();
            user.setType(0);
            when(users.getById(1L)).thenReturn(user);
            var candidateAuthorities = List.of(new SimpleGrantedAuthority("ROLE_cdt"));
            var candidate = new LoggedInUserDetails(1L, 1L, "user", "user@example.com", "User",
                    false, false, candidateAuthorities);
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(candidate, null, candidateAuthorities));
            var candidateInfo = controller.getUserInfo().getResult();
            assertEquals("", candidateInfo.getPath());
            assertEquals(true, candidateInfo.isCandidate());
            var candidateJson = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                    .valueToTree(candidateInfo);
            assertTrue(candidateJson.path("cdt").asBoolean());
            assertTrue(candidateJson.path("jb_enabled").isBoolean());
            assertTrue(candidateJson.has("sb"));
            assertFalse(candidateJson.has("candidate"));
            verify(tenants, never()).findCurrentUserBranding("");

            var staffAuthorities = List.of(new SimpleGrantedAuthority("ROLE_rec"));
            var staff = new LoggedInUserDetails(1L, 1L, "user", "user@example.com", "User",
                    false, false, staffAuthorities);
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(staff, null, staffAuthorities));
            user.setType(1);
            assertTrue(controller.getUserInfo().getResult().isCandidate());
            verify(tenants, never()).findCurrentUserBranding("");
            user.setType(0);
            when(tenants.findCurrentUserBranding("")).thenReturn(new TenantService.UserBranding("own-brand", false,
                    new TenantService.SidebarBranding(SubscriptionTier.PLUS, "/logo", "/favicon")));
            var json = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                    .valueToTree(controller.getUserInfo());
            assertEquals("own-brand", json.path("result").path("path").asText());
            assertTrue(json.path("result").path("cdt").isBoolean());
            assertTrue(json.path("result").path("jb_enabled").isBoolean());
            assertEquals(false, json.path("result").path("cdt").asBoolean());
            assertEquals(false, json.path("result").path("jb_enabled").asBoolean());
            assertEquals("PLUS", json.path("result").path("sb").path("subscription_tier").asText());
            assertEquals("/logo", json.path("result").path("sb").path("header_logo_url").asText());
            assertEquals("/favicon", json.path("result").path("sb").path("favicon_url").asText());
            assertFalse(json.path("result").has("candidate"));
            assertFalse(json.path("result").has("job_board_enabled"));
            assertFalse(json.path("result").has("sidebar_branding"));
        }
    }
}
