package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.dto.InviteUserReq;
import com.deepconnect.ats.auth.dto.LoginGoogleReq;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.GoogleAuthService;
import com.deepconnect.ats.auth.service.LoggedInUserDetailsService;
import com.deepconnect.ats.auth.service.RefreshTokenService;
import com.deepconnect.ats.auth.service.RegisterCandidateService;
import com.deepconnect.ats.common.security.JwtManager;
import com.deepconnect.ats.common.exception.UnauthorizedException;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import org.springframework.security.authentication.AuthenticationManager;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.tenant.dto.TenantResBase;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantService;
import com.deepconnect.ats.rbac.repo.UserRoleRepository;
import com.deepconnect.ats.rbac.service.UserRoleService;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.user.repo.UserRepository;
import com.deepconnect.ats.user.dto.LockUserReq;
import com.deepconnect.ats.user.dto.UnlockUserReq;
import com.deepconnect.ats.user.dto.UpdateUserReq;
import com.deepconnect.ats.user.dto.UserRes;
import com.deepconnect.ats.user.dto.UserSearchQuery;
import com.deepconnect.ats.user.controller.UserController;
import com.deepconnect.ats.user.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

@ExtendWith(MockitoExtension.class)
class UserManagementTenantTest {
    @Mock UserRepository users;
    @Mock TenantRepository tenants;
    @Mock UserRoleRepository userRoles;
    @Mock UserRoleService userRoleService;
    @InjectMocks UserService service;
    @InjectMocks UserServiceV2 serviceV2;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void login(boolean admin) {
        var authorities = admin ? List.of(new SimpleGrantedAuthority("clnsa")) : List.<SimpleGrantedAuthority>of();
        var user = new LoggedInUserDetails(10L, 1L, "user", "user@example.com", "User", false, false, authorities);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
    }

    @Test
    void ordinaryUserCannotChooseAnotherTenant() {
        login(false);
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        serviceV2.findAll(new AtsPageQuery(), "other", null);
        verify(users).findAll(any(Specification.class), any(Pageable.class));
        verifyNoInteractions(tenants);
    }

    @Test
    void nonAdminUsesRoleExclusionBeforePaginationAndStatusFiltering() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setPublicId("regular-user");
        user.setEmail("regular@example.com");
        var query = new AtsPageQuery();
        query.setPageNum(2);
        query.setPageSize(1);
        when(users.findAll(any(Specification.class), eq(PageRequest.of(1, 1))))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(1, 1), 2));
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("rec"));
        var result = serviceV2.findAll(query, null, 1);
        assertEquals(2, result.getTotalCount());
        assertEquals("regular-user", result.getDataList().get(0).getId());
        verify(users).findAll(any(Specification.class), eq(PageRequest.of(1, 1)));
        verify(users, never()).findByTenantIdAndDeactivated(any(), any(), any());
    }

    @Test
    void activeListsFilterByNotDeactivatedForBothAdminScopes() {
        login(false);
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        serviceV2.findAll(new AtsPageQuery(), null, 0);

        login(true);
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndPublicId("company")).thenReturn(Optional.of(tenant));
        serviceV2.findAll(new AtsPageQuery(), "company", 0);
        verify(users, times(2)).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void systemAdminMustSelectAnExistingCompany() {
        login(true);
        assertEquals(0, serviceV2.findAll(new AtsPageQuery(), null, null).getTotalCount());
        verifyNoInteractions(users);
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndPublicId("company")).thenReturn(Optional.of(tenant));
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        serviceV2.findAll(new AtsPageQuery(), "company", null);
        serviceV2.findAll(new AtsPageQuery(), "company", 1);
        verify(users, times(2)).findAll(any(Specification.class), any(Pageable.class));
        verify(users, never()).findByTenantIdForNonSystemAdmin(any(), any(), any(), any());
        tenant.setType(TenantType.PUBLIC);
        assertThrows(InternalServerException.class, () -> serviceV2.findAll(new AtsPageQuery(), "company", null));
    }

    @Test
    void legacySaveCannotCreateUsersOrEditAnotherTenant() {
        login(false);
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(new UpdateUserReq()));
        User user = new User();
        user.setTenantId(20L);
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicId("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(20L)).thenReturn(Optional.of(tenant));
        var request = new UpdateUserReq();
        request.setId("userpublicid");
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(request));
        verify(users, never()).save(any());
    }

    @Test
    void systemAdminCannotUseUserManagementToChangeCandidateAccounts() {
        login(true);
        User user = new User();
        user.setTenantId(1L);
        Tenant tenant = new Tenant();
        LockUserReq lockUserReq = new LockUserReq("userpublicid", null);
        tenant.setType(TenantType.PUBLIC);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(1L)).thenReturn(Optional.of(tenant));
        assertThrows(AccessDeniedException.class, () -> serviceV2.lockUser(lockUserReq));
    }

    @Test
    void pendingInvitationEmailCannotBeChanged() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setTenantId(10L);
        user.setEmail("original@example.com");
        user.setInvitationTokenHash("pending");
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicId("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        var request = new UpdateUserReq();
        request.setId("userpublicid");
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(request));
        verify(users, never()).save(any());
    }

    @Test
    void editSavesSeparateNamesAndReplacesRolesWithOneRole() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setPublicId("userpublicid");
        user.setTenantId(10L);
        user.setEmail("jane@example.com");
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicId("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("rec", "itv"));
        when(users.save(user)).thenReturn(user);
        var request = new UpdateUserReq();
        request.setId("userpublicid");
        request.setFirstName(" Mary Ann ");
        request.setLastName(" Van Buren ");
        request.setRole(RoleType.HIRING_MANAGER);
        serviceV2.update(request);
        assertEquals("Mary Ann", user.getFirstName());
        assertEquals("Van Buren", user.getLastName());
        verify(userRoles).deleteByUserId(42L);
        verify(userRoleService).addUserToRole(RoleType.HIRING_MANAGER, 42L, "userpublicid");
    }

    @Test
    void editRejectsMultipleRolesAndUnauthorizedSystemAdminRole() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setTenantId(10L);
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicId("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("rec"));
        var request = new UpdateUserReq();
        request.setId("userpublicid");
        request.setRole(RoleType.RECRUITER);
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(request));
        request.setRole(RoleType.SYSTEM_ADMIN);
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(request));
        request.setRole(null);
        assertThrows(AccessDeniedException.class, () -> serviceV2.update(request));
        verify(users, never()).save(any());
        verifyNoInteractions(userRoleService);
    }

    @Test
    void lockingAndUnlockingUpdatesLockDetailsWithoutChangingStatus() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setTenantId(10L);
        user.setDeactivated(true);
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(10L)).thenReturn(Optional.of(tenant));
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("rec"));

        serviceV2.lockUser(new LockUserReq("userpublicid", "  investigation  "));
        assertTrue(user.getLocked());
        assertNotNull(user.getLockedDateTime());
        assertEquals(1L, user.getLockedByUserId());
        assertEquals("User", user.getLockedByUserName());
        assertEquals("investigation", user.getLockReason());
        assertEquals(1, user.getDeactivated());
        serviceV2.lockUser(new LockUserReq("userpublicid", "replacement"));
        assertEquals("investigation", user.getLockReason());

        serviceV2.unlockUser(new UnlockUserReq("userpublicid"));
        assertFalse(user.getLocked());
        assertNull(user.getLockedDateTime());
        assertNull(user.getLockedByUserId());
        assertNull(user.getLockedByUserName());
        assertNull(user.getLockReason());
        assertEquals(1, user.getDeactivated());
        serviceV2.lockUser(new LockUserReq("userpublicid", "  "));
        assertNull(user.getLockReason());
    }

    @Test
    void ordinaryUserCannotLockOtherTenantsOrSystemAdmins() {
        login(false);
        User user = new User();
        user.setId(42L);
        user.setTenantId(20L);
        Tenant tenant = new Tenant();
        tenant.setType(TenantType.CLIENT);
        when(users.findByPublicIdForUpdate("userpublicid")).thenReturn(Optional.of(user));
        when(tenants.findByDeactivatedFalseAndId(anyLong())).thenReturn(Optional.of(tenant));
        assertThrows(AccessDeniedException.class, () -> serviceV2.lockUser(new LockUserReq("userpublicid", null)));
        user.setTenantId(10L);
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("sa"));
        assertThrows(AccessDeniedException.class, () -> serviceV2.unlockUser(new UnlockUserReq("userpublicid")));
        verify(users, never()).save(any());
    }

    @Test
    void lockedListUsesTenantScopeAndExcludesSystemAdminsBeforePagination() {
        login(false);
        var query = new AtsPageQuery();
        query.setPageNum(2);
        query.setPageSize(1);
        User user = new User();
        user.setId(42L);
        user.setLocked(true);
        when(users.findAll(any(Specification.class), eq(PageRequest.of(1, 1))))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(1, 1), 2));
        when(users.findRoleCodesByUserId(42L)).thenReturn(List.of("rec"));
        var result = serviceV2.findLocked(query, "other");
        assertEquals(2, result.getTotalCount());
        assertTrue(result.getDataList().get(0).isLocked());
        verifyNoInteractions(tenants);
        verify(users).findAll(any(Specification.class), eq(PageRequest.of(1, 1)));
    }

    @Test
    void systemAdminCanListLockedUsersInSelectedCompany() {
        login(true);
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setType(TenantType.CLIENT);
        when(tenants.findByDeactivatedFalseAndPublicId("company")).thenReturn(Optional.of(tenant));
        when(users.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        serviceV2.findLocked(new AtsPageQuery(), "company");
        verify(users).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void lockedUserCannotLogInWithGoogle() throws Exception {
        var google = mock(GoogleAuthService.class);
        var registerCandidateService = mock(RegisterCandidateService.class);
        var tokens = mock(RefreshTokenService.class);
        var jwt = mock(JwtManager.class);
        var auth = new AuthService(jwt, mock(LoggedInUserDetailsService.class), tokens,
                mock(AuthenticationManager.class), google, registerCandidateService,
                mock(com.deepconnect.ats.jobapplication.repo.JobApplicationRepository.class));
        var request = new LoginGoogleReq();
        request.setToken("token");
        var payload = new GoogleIdToken.Payload();
        payload.setEmail("jane@example.com");
        payload.setEmailVerified(true);
        when(google.verifyGoogleToken("token")).thenReturn(payload);
        User user = new User();
        user.setEmail("jane@example.com");
        user.setLocked(true);
        when(registerCandidateService.registerOrLoginGoogle("jane@example.com", null, null)).thenReturn(user);
        assertThrows(UnauthorizedException.class, () -> auth.loginGoogle(request));
        verifyNoInteractions(jwt, tokens);
    }

    @Test
    void managementContractsUsePublicIds() throws Exception {
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        User user = new User();
        user.setId(42L);
        user.setPublicId("public-user");
        user.setEmail("jane@example.com");
        user.setDeactivated(false);
        user.setDeactivated(true);
        user.setLocked(true);
        user.setLockReason("Policy review");
        user.setInvitationTokenHash("pending");
        var userJson = mapper.valueToTree(UserRes.from(user, RoleType.RECRUITER));
        assertEquals("public-user", userJson.get("id").asText());
        assertFalse(userJson.has("public_id"));
        assertFalse(userJson.has("status"));
        assertTrue(userJson.get("deactivated").asBoolean());
        assertTrue(userJson.get("locked").asBoolean());
        assertTrue(userJson.get("invitation_pending").asBoolean());
        assertEquals("Policy review", userJson.get("lock_reason").asText());
        user.setLocked(false);
        assertTrue(mapper.valueToTree(UserRes.from(user, RoleType.RECRUITER)).get("lock_reason").isNull());
        Tenant tenant = new Tenant();
        tenant.setId(20L);
        tenant.setPublicId("public-tenant");
        tenant.setName("Company");
        var tenantJson = mapper.valueToTree(TenantResBase.from(tenant));
        assertEquals("public-tenant", tenantJson.get("id").asText());
        assertFalse(tenantJson.has("public_id"));
        assertEquals("public-user", mapper.readValue("{\"id\":\"public-user\"}", UpdateUserReq.class).getId());
        var edit = mapper.readValue("{\"id\":\"public-user\",\"first_name\":\"Mary Ann\",\"last_name\":\"Van Buren\",\"roles\":[\"rec\"]}", UpdateUserReq.class);
        assertEquals("Mary Ann", edit.getFirstName());
        assertEquals("Van Buren", edit.getLastName());
        var invitation = mapper.readValue("{\"first_name\":\"Jane\",\"last_name\":\"Doe\",\"email\":\"jane@example.com\",\"role\":\"RECRUITER\",\"tenant_id\":\"public-tenant\"}", InviteUserReq.class);
        assertEquals("public-tenant", invitation.getTenantId());
    }

    @Test
    void managementEndpointsBindRenamedIdentifiers() throws Exception {
        UserServiceV2 mockedServiceV2 = mock(UserServiceV2.class);
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(mock(UserService.class), mockedServiceV2, mock(TenantService.class))).build();
        mvc.perform(get("/api/user/list/all").param("tenantId", "public-tenant"))
                .andExpect(status().isOk());
        verify(mockedServiceV2).findAll(any(AtsPageQuery.class), eq("public-tenant"), isNull());

        when(mockedServiceV2.update(any(UpdateUserReq.class))).thenReturn("public-user");
        mvc.perform(post("/api/user/saveUser").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"public-user\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.id").value("public-user"))
                .andExpect(jsonPath("$.result.public_id").doesNotExist());
        verify(mockedServiceV2).update(argThat(request -> "public-user".equals(request.getId())));

        mvc.perform(get("/api/user/list/locked").param("tenantId", "public-tenant"))
                .andExpect(status().isOk());
        verify(mockedServiceV2).findLocked(any(AtsPageQuery.class), eq("public-tenant"));
        mvc.perform(post("/api/user/lock").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"public-user\",\"reason\":\"review\"}"))
                .andExpect(status().isOk());
        verify(mockedServiceV2).lockUser(new LockUserReq("public-user", "review"));
        mvc.perform(post("/api/user/unlock").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"public-user\"}"))
                .andExpect(status().isOk());
        verify(mockedServiceV2).unlockUser(new UnlockUserReq("public-user"));
        mvc.perform(post("/api/user/lock").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"\",\"reason\":\"review\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/user/lock").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"public-user\",\"reason\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void managementListBindsFiltersAndSortingForAllTabs() throws Exception {
        UserServiceV2 mockedServiceV2 = mock(UserServiceV2.class);
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(mock(UserService.class), mockedServiceV2, mock(TenantService.class))).build();
        for (String endpoint : List.of("/api/user/list/all", "/api/user/list/active",
                "/api/user/list/inactive", "/api/user/list/locked")) {
            mvc.perform(get(endpoint).param("pageNum", "2").param("pageSize", "5")
                    .param("name", "Jane").param("email", "example").param("role", "rec")
                    .param("userStatus", "locked").param("joinDate", "2026-01-03")
                    .param("orderBy", "join_date").param("isAsc", "true"))
                    .andExpect(status().isOk());
        }
        var queries = org.mockito.ArgumentCaptor.forClass(UserSearchQuery.class);
        verify(mockedServiceV2, times(3)).findAll(queries.capture(), isNull(), nullable(Integer.class));
        verify(mockedServiceV2).findLocked(queries.capture(), isNull());
        for (UserSearchQuery query : queries.getAllValues()) {
            assertEquals(2, query.getPageNum());
            assertEquals(5, query.getPageSize());
            assertEquals("Jane", query.getName());
            assertEquals("example", query.getEmail());
            assertEquals("rec", query.getRole());
            assertEquals("locked", query.getUserStatus());
            assertEquals(java.time.LocalDate.of(2026, 1, 3), query.getJoinDate());
            assertEquals("join_date", query.getOrderBy());
            assertTrue(query.getIsAsc());
        }
    }
}
