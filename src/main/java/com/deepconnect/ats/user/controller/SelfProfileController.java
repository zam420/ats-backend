package com.deepconnect.ats.user.controller;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.service.RefreshTokenService;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.security.PasswordEncoderService;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/user/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class SelfProfileController {
    private final UserRepository users;
    private final PasswordEncoderService passwords;
    private final RefreshTokenService refreshTokens;

    public record Profile(String firstName, String lastName, String phone, String email) {}
    public record ProfileUpdate(
            @NotBlank @Size(min = 2, max = 50) String firstName,
            @NotBlank @Size(min = 2, max = 50) String lastName,
            @Pattern(regexp = "^$|^.{4,30}$") String phone) {
        public ProfileUpdate {
            firstName = firstName == null ? null : firstName.trim();
            lastName = lastName == null ? null : lastName.trim();
            phone = phone == null ? null : phone.trim();
        }
    }
    public record PasswordUpdate(@NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 20) String newPassword) {}

    private User currentUser() {
        return users.findById(AuthService.getLoggedInUser().getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResult<Profile> profile() {
        User user = currentUser();
        return ApiResult.success(new Profile(user.getFirstName(), user.getLastName(), user.getPhone(), user.getEmail()));
    }

    @PostMapping
    @Transactional
    public ApiResult<Boolean> update(@Valid @RequestBody ProfileUpdate request) {
        User user = currentUser();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim());
        user.setModifiedDateTime(LocalDateTime.now());
        users.save(user);
        return ApiResult.success(true);
    }

    @PostMapping("/password")
    @Transactional
    public ApiResult<Boolean> password(@Valid @RequestBody PasswordUpdate request) {
        User user = currentUser();
        if (user.getPassword() == null || !passwords.checkPassword(request.currentPassword(), user.getPassword())) {
            throw new CustomException(CustomExceptionType.AUTH_INVALID);
        }
        user.setPassword(passwords.saltAndHash(request.newPassword()));
        user.setModifiedDateTime(LocalDateTime.now());
        users.save(user);
        refreshTokens.deleteByUserId(user.getId());
        return ApiResult.success(true);
    }
}
