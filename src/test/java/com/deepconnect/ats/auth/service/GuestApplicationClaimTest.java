package com.deepconnect.ats.auth.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.dto.LoginReq;
import com.deepconnect.ats.auth.model.RefreshToken;
import com.deepconnect.ats.common.enums.JwtType;
import com.deepconnect.ats.common.security.JwtManager;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GuestApplicationClaimTest {
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final AuthenticationManager manager = mock(AuthenticationManager.class);
    private final RefreshTokenService tokens = mock(RefreshTokenService.class);
    private final JwtManager jwt = mock(JwtManager.class);
    private final AuthService auth = new AuthService(jwt, mock(LoggedInUserDetailsService.class), tokens,
            manager, mock(GoogleAuthService.class), mock(RegisterCandidateService.class), applications);

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    private void login(Long tenantId, boolean deactivated, boolean candidate) {
        var authorities = candidate ? List.of(new SimpleGrantedAuthority("jpsc")) : List.<SimpleGrantedAuthority>of();
        var user = new LoggedInUserDetails(tenantId, 7L, "user", "ada@example.com", "Ada", deactivated, false, authorities);
        when(manager.authenticate(any())).thenReturn(new UsernamePasswordAuthenticationToken(user, null, authorities));
        RefreshToken refresh = new RefreshToken();
        refresh.setToken("refresh");
        refresh.setExpiryDate(LocalDateTime.now().plusDays(1));
        when(tokens.createRefreshToken(eq(7L), eq("ada@example.com"), anyBoolean())).thenReturn(refresh);
        when(jwt.generateToken(eq(JwtType.ENCRYPTED), any())).thenReturn("access");
        ReflectionTestUtils.setField(auth, "refreshCookieName", "refresh_token");
        auth.login(new LoginReq("ada@example.com", "password"));
    }

    @Test
    void claimsOnlyForActivatedCandidateAccounts() {
        login(1L, false, true);
        verify(applications).claimGuestApplications(7L, "ada@example.com");
        reset(applications);
        login(1L, true, true);
        login(2L, false, true);
        login(1L, false, false);
        verifyNoInteractions(applications);
    }
}
