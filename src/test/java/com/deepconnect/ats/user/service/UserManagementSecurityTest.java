package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.deepconnect.ats.auth.controller.AuthController;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.RegisterCandidateService;
import com.deepconnect.ats.auth.service.RegisterTenantUserService;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.model.Role;
import com.deepconnect.ats.tenant.controller.TenantController;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.user.controller.UserController;
import com.deepconnect.ats.user.dto.LockUserReq;
import com.deepconnect.ats.user.dto.UnlockUserReq;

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
        @Bean UserController controller(UserService users, UserServiceV2 usersV2) {
            return new UserController(users, usersV2);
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
}
