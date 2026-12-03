package com.deepconnect.ats.user.controller;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.RefreshTokenService;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SelfProfileControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoderService passwords = mock(PasswordEncoderService.class);
    private final RefreshTokenService refresh = mock(RefreshTokenService.class);
    private final SelfProfileController controller = new SelfProfileController(users, passwords, refresh);

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void onlyUpdatesCurrentUserAndRequiresCurrentPassword() {
        var principal = new LoggedInUserDetails(1L, 7L, "user", "ada@example.com", "Ada", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null));
        User user = new User();
        user.setId(7L);
        user.setPassword("hash");
        when(users.findById(7L)).thenReturn(Optional.of(user));
        controller.update(new SelfProfileController.ProfileUpdate(" Ada ", " Lovelace ", " 12345 "));
        assertEquals("Ada", user.getFirstName());
        assertEquals("Lovelace", user.getLastName());
        assertEquals("12345", user.getPhone());
        assertThrows(CustomException.class, () -> controller.password(new SelfProfileController.PasswordUpdate("wrong", "newpassword")));
        verify(refresh, never()).deleteByUserId(anyLong());
        when(passwords.checkPassword("right", "hash")).thenReturn(true);
        when(passwords.saltAndHash("newpassword")).thenReturn("new-hash");
        controller.password(new SelfProfileController.PasswordUpdate("right", "newpassword"));
        assertEquals("new-hash", user.getPassword());
        verify(refresh).deleteByUserId(7L);
    }
}
