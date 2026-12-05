package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantSmtpTestServiceTest {
    private final TenantRepository repository = mock(TenantRepository.class);
    private final TenantSmtpSecret secrets = mock(TenantSmtpSecret.class);
    private final TenantSmtpTestService service = spy(new TenantSmtpTestService(repository, new TenantAccessService(), secrets));
    private final JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
    private final LoggedInUserDetails user = new LoggedInUserDetails(
            1L, 2L, "user-id", "recipient@example.test", "user", false, false, List.of());

    private TenantSmtpReq request() {
        TenantSmtpReq request = new TenantSmtpReq();
        request.setHost("smtp.example.test");
        request.setPort(587);
        request.setUsername("sender@example.test");
        request.setSecurity(SmtpSecurityType.STARTTLS);
        request.setPassword("secret");
        return request;
    }

    @Test
    void testSendsOnlyToAuthenticatedUserAndReportsAuthenticationFailure() throws Exception {
        doReturn(sender).when(service).createSender();
        when(sender.getJavaMailProperties()).thenReturn(new Properties());
        when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testForNewTenant(request()).sent());
            ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
            verify(sender).send(message.capture());
            assertEquals("recipient@example.test", message.getValue().getRecipients(Message.RecipientType.TO)[0].toString());
            assertEquals(1, message.getValue().getAllRecipients().length);
            doThrow(new MailAuthenticationException("failure containing secret")).when(sender).send(any(MimeMessage.class));
            var failure = service.testForNewTenant(request());
            assertFalse(failure.sent());
            assertEquals("authentication", failure.reason());
        }
    }

    @Test
    void savedPasswordCannotBeUsedForChangedServerOrAnotherTenantsAccount() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(2L);
        TenantSmtpAccount account = new TenantSmtpAccount();
        account.setId("own-account");
        account.setHost("smtp.example.test");
        account.setPort(587);
        account.setUsername("sender@example.test");
        account.setSecurity(SmtpSecurityType.STARTTLS);
        account.setPasswordEncrypted("encrypted");
        tenant.getSmtpAccounts().add(account);
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        TenantSmtpReq request = request();
        request.setId("own-account");
        request.setPassword("");
        request.setHost("other.example.test");
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(IllegalArgumentException.class, () -> service.testForTenant("tenant", request));
            request.setId("foreign-account");
            assertThrows(IllegalArgumentException.class, () -> service.testForTenant("tenant", request));
        }
        verifyNoInteractions(secrets);
    }

    @Test
    void unchangedSavedSettingsUseDecryptedPasswordForAuthorizedTenant() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(2L);
        TenantSmtpAccount account = new TenantSmtpAccount();
        account.setId("own-account");
        account.setHost("smtp.example.test");
        account.setPort(587);
        account.setUsername("sender@example.test");
        account.setSecurity(SmtpSecurityType.STARTTLS);
        account.setPasswordEncrypted("encrypted");
        tenant.getSmtpAccounts().add(account);
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        when(secrets.decrypt("encrypted")).thenReturn("saved-secret");
        doReturn(sender).when(service).createSender();
        when(sender.getJavaMailProperties()).thenReturn(new Properties());
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        TenantSmtpReq request = request();
        request.setId("own-account");
        request.setPassword("");
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testForTenant("tenant", request).sent());
            verify(sender).setPassword("saved-secret");
            tenant.setOwnerId(999L);
            assertThrows(RuntimeException.class, () -> service.testForTenant("tenant", request));
        }
        verify(secrets, times(1)).decrypt("encrypted");
    }
}
