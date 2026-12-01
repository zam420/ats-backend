package com.deepconnect.ats.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.deepconnect.ats.auth.dto.ForgotPasswordReq;
import com.deepconnect.ats.common.email.EmailContent;
import com.deepconnect.ats.common.email.EmailLocalizationService;
import com.deepconnect.ats.common.email.EmailService;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.user.repo.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserPasswordResetTest {
    @Mock UserRepository users;
    @Mock EmailLocalizationService emailLocalization;
    @Mock EmailService mail;
    @InjectMocks UserServiceV2 service;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "passwordResetCodeLength", 8);
        ReflectionTestUtils.setField(service, "passwordResetCodeValidMinutes", 15);
    }

    @Test
    void recentResetRequestKeepsExistingCodeAndDoesNotSendEmail() {
        User user = new User();
        user.setPasswordResetCode("existing");
        LocalDateTime sentAt = LocalDateTime.now().minusMinutes(1);
        user.setPasswordResetCodeSentDateTime(sentAt);
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));

        service.forgotPassword(new ForgotPasswordReq(" User@example.com "));

        assertEquals("existing", user.getPasswordResetCode());
        assertEquals(sentAt, user.getPasswordResetCodeSentDateTime());
        verify(users, never()).save(any());
        verifyNoInteractions(mail, emailLocalization);
    }

    @Test
    void expiredOrMissingTimestampGeneratesAndSendsNewCode() {
        for (LocalDateTime sentAt : new LocalDateTime[] { null, LocalDateTime.now().minusMinutes(16) }) {
            User user = new User();
            user.setPasswordResetCode("old");
            user.setPasswordResetCodeSentDateTime(sentAt);
            when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
            when(users.save(user)).thenReturn(user);
            when(emailLocalization.getEmailContent(any(), anyMap())).thenReturn(new EmailContent("Subject", "Body"));

            service.forgotPassword(new ForgotPasswordReq("user@example.com"));

            assertNotEquals("old", user.getPasswordResetCode());
            assertNotNull(user.getPasswordResetCodeSentDateTime());
            verify(mail, atLeastOnce()).sendEmail("user@example.com", "Subject", "Body");
        }
        verify(mail, times(2)).sendEmail("user@example.com", "Subject", "Body");
    }
}
