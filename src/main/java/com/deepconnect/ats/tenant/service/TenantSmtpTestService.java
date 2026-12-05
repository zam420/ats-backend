package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.SendFailedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLException;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantSmtpTestService {
    private final TenantRepository tenants;
    private final TenantAccessService access;
    private final TenantSmtpSecret secrets;

    public record TestResult(boolean sent, String reason) {}

    @Transactional(readOnly = true)
    public TestResult testForNewTenant(TenantSmtpReq request) {
        return test(request, null);
    }

    @Transactional(readOnly = true)
    public TestResult testForTenant(String tenantId, TenantSmtpReq request) {
        Tenant tenant = tenants.findByDeactivatedFalseAndPublicId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        access.assertWriteAccess(AuthService.getLoggedInUser(), tenant);
        return test(request, tenant);
    }

    @Transactional(readOnly = true)
    public TestResult testForCurrentBrand(TenantSmtpReq request) {
        Tenant tenant = tenants.findByDeactivatedFalseAndId(AuthService.getLoggedInUser().getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        return test(request, tenant);
    }

    private TestResult test(TenantSmtpReq request, Tenant tenant) {
        TenantSmtpAccount account = null;
        if (request.getId() != null) {
            if (tenant == null) throw new IllegalArgumentException("SMTP account does not belong to tenant");
            account = tenant.getSmtpAccounts().stream()
                    .filter(item -> Objects.equals(item.getId(), request.getId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("SMTP account does not belong to tenant"));
        }
        String password = request.getPassword();
        if (password == null || password.isEmpty()) {
            if (account == null || !account.getHost().equals(request.getHost().trim())
                    || !account.getPort().equals(request.getPort())
                    || !account.getUsername().equalsIgnoreCase(request.getUsername().trim())
                    || account.getSecurity() != request.getSecurity()) {
                throw new IllegalArgumentException("Enter the password to test changed SMTP settings");
            }
            password = secrets.decrypt(account.getPasswordEncrypted());
        }
        JavaMailSenderImpl sender = createSender();
        sender.setHost(request.getHost().trim());
        sender.setPort(request.getPort());
        sender.setUsername(request.getUsername().trim());
        sender.setPassword(password);
        var properties = sender.getJavaMailProperties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        properties.put("mail.smtp.ssl.checkserveridentity", "true");
        switch (request.getSecurity()) {
            case STARTTLS -> {
                properties.put("mail.smtp.starttls.enable", "true");
                properties.put("mail.smtp.starttls.required", "true");
            }
            case TLS -> properties.put("mail.smtp.ssl.enable", "true");
            case NONE -> { }
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message);
            helper.setFrom(request.getUsername().trim());
            helper.setTo(AuthService.getLoggedInUser().getEmail());
            helper.setSubject("SMTP test email");
            helper.setText("This is a test of your configured email account.");
            sender.send(message);
            return new TestResult(true, null);
        } catch (MailAuthenticationException ex) {
            log.warn("SMTP test authentication failed for user {}", AuthService.getLoggedInUser().getPublicId());
            return new TestResult(false, "authentication");
        } catch (MailException | MessagingException ex) {
            log.warn("SMTP test delivery failed for user {}: {}", AuthService.getLoggedInUser().getPublicId(), ex.getClass().getSimpleName());
            return new TestResult(false, failureReason(ex));
        }
    }

    private String failureReason(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof AuthenticationFailedException) return "authentication";
            if (cause instanceof UnknownHostException) return "host";
            if (cause instanceof SocketTimeoutException) return "timeout";
            if (cause instanceof SSLException) return "tls";
            if (cause instanceof ConnectException) return "connection";
            if (cause instanceof SendFailedException) return "rejected";
        }
        return "delivery";
    }

    protected JavaMailSenderImpl createSender() {
        return new JavaMailSenderImpl();
    }
}
