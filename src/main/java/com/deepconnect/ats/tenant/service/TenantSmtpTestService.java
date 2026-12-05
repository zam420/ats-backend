package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpTestReq;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.SendFailedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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
    private final TenantLogoStorage logos;
    private final JavaMailSender systemSender;

    @Value("${spring.mail.username:}")
    private String systemDefaultEmail;

    public record TestResult(boolean sent, String reason) {}

    @Transactional(readOnly = true)
    public TestResult testForNewTenant(TenantSmtpReq request) {
        return test(request, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public TestResult testForTenant(String tenantId, TenantSmtpReq request) {
        Tenant tenant = tenants.findByDeactivatedFalseAndPublicId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        access.assertWriteAccess(AuthService.getLoggedInUser(), tenant);
        return test(request, tenant, null, null, null);
    }

    @Transactional(readOnly = true)
    public TestResult testForCurrentBrand(TenantSmtpReq request) {
        Tenant tenant = tenants.findByDeactivatedFalseAndId(AuthService.getLoggedInUser().getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        return test(request, tenant, null, null, null);
    }

    @Transactional(readOnly = true)
    public TestResult testForTenant(String tenantId, TenantSmtpTestReq request, MultipartFile header, MultipartFile footer) {
        Tenant tenant = tenants.findByDeactivatedFalseAndPublicId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        access.assertWriteAccess(AuthService.getLoggedInUser(), tenant);
        return test(request.getAccount(), tenant, request, header, footer);
    }

    @Transactional(readOnly = true)
    public TestResult testForCurrentBrand(TenantSmtpTestReq request, MultipartFile header, MultipartFile footer) {
        Tenant tenant = tenants.findByDeactivatedFalseAndId(AuthService.getLoggedInUser().getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        return test(request.getAccount(), tenant, request, header, footer);
    }

    private record InlineBanner(InputStreamSource source, String contentType) {}

    private InlineBanner banner(boolean enabled, boolean removed, MultipartFile upload, String savedPath,
            TenantLogoStorage.ImageType type) {
        if (removed && upload != null) throw new IllegalArgumentException("Cannot upload and remove the same email banner");
        if (!enabled) return null;
        if (upload != null) {
            var image = logos.validateImage(upload, type);
            return new InlineBanner(new ByteArrayResource(image.data()), imageContentType(image.extension()));
        }
        if (removed || savedPath == null) throw new IllegalArgumentException("An enabled email banner needs an image");
        return new InlineBanner(new FileSystemResource(logos.getPath(savedPath)),
                imageContentType(savedPath.substring(savedPath.lastIndexOf('.') + 1)));
    }

    private String imageContentType(String extension) {
        return switch (extension) {
            case "png" -> "image/png";
            case "jpg" -> "image/jpeg";
            case "svg" -> "image/svg+xml";
            default -> throw new IllegalArgumentException("Unsupported email banner format");
        };
    }

    public TestResult testEmailTemplate(Tenant tenant, String from, String subject, String html) {
        return sendEmailTemplate(tenant, AuthService.getLoggedInUser().getEmail(), from, subject, html, true);
    }

    public TestResult sendEmailTemplate(Tenant tenant, String recipient, String from, String subject, String html) {
        return sendEmailTemplate(tenant, recipient, from, subject, html, false);
    }

    private TestResult sendEmailTemplate(Tenant tenant, String recipient, String from, String subject, String html,
            boolean requireEnabledBanner) {
        String candidate = from.trim();
        String address;
        JavaMailSender sender;
        if (!systemDefaultEmail.isBlank() && candidate.equalsIgnoreCase(systemDefaultEmail)) {
            sender = systemSender;
            address = systemDefaultEmail;
        } else {
            TenantSmtpAccount account = tenant.getSmtpAccounts().stream()
                    .filter(item -> item.getUsername().equalsIgnoreCase(candidate))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("From email address is not configured for this tenant"));
            address = account.getUsername();
            var tenantSender = createSender();
            configureSender(tenantSender, account.getHost(), account.getPort(), address,
                    secrets.decrypt(account.getPasswordEncrypted()), account.getSecurity());
            sender = tenantSender;
        }
        InlineBanner header = banner(tenant.isEmailHeaderBannerEnabled()
                        && (requireEnabledBanner || tenant.getEmailHeaderBannerPath() != null), false, null,
                tenant.getEmailHeaderBannerPath(), TenantLogoStorage.ImageType.EMAIL_HEADER_BANNER);
        InlineBanner footer = banner(tenant.isEmailFooterBannerEnabled()
                        && (requireEnabledBanner || tenant.getEmailFooterBannerPath() != null), false, null,
                tenant.getEmailFooterBannerPath(), TenantLogoStorage.ImageType.EMAIL_FOOTER_BANNER);
        return send(sender, recipient, address, subject, null, html, header, footer);
    }

    private TestResult test(TenantSmtpReq request, Tenant tenant, TenantSmtpTestReq banners,
            MultipartFile headerUpload, MultipartFile footerUpload) {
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
        InlineBanner header = banners == null ? null : banner(banners.isEmailHeaderBannerEnabled(),
                banners.isRemoveEmailHeaderBanner(), headerUpload, tenant.getEmailHeaderBannerPath(),
                TenantLogoStorage.ImageType.EMAIL_HEADER_BANNER);
        InlineBanner footer = banners == null ? null : banner(banners.isEmailFooterBannerEnabled(),
                banners.isRemoveEmailFooterBanner(), footerUpload, tenant.getEmailFooterBannerPath(),
                TenantLogoStorage.ImageType.EMAIL_FOOTER_BANNER);
        JavaMailSenderImpl sender = createSender();
        configureSender(sender, request.getHost(), request.getPort(), request.getUsername(), password, request.getSecurity());
        return send(sender, AuthService.getLoggedInUser().getEmail(), request.getUsername().trim(), "SMTP test email",
                "This is a test of your configured email account.", null, header, footer);
    }

    private void configureSender(JavaMailSenderImpl sender, String host, int port, String username, String password,
            SmtpSecurityType security) {
        sender.setHost(host.trim());
        sender.setPort(port);
        sender.setUsername(username.trim());
        sender.setPassword(password);
        var properties = sender.getJavaMailProperties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        properties.put("mail.smtp.ssl.checkserveridentity", "true");
        switch (security) {
            case STARTTLS -> {
                properties.put("mail.smtp.starttls.enable", "true");
                properties.put("mail.smtp.starttls.required", "true");
            }
            case TLS -> properties.put("mail.smtp.ssl.enable", "true");
            case NONE -> { }
        }
    }

    private TestResult send(JavaMailSender sender, String recipient, String from, String subject, String text, String html,
            InlineBanner header, InlineBanner footer) {
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, header != null || footer != null, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipient);
            helper.setSubject(subject);
            if (header == null && footer == null && html == null) {
                helper.setText(text);
            } else {
                String imageStyle = "max-width:600px;max-height:250px;width:auto;height:auto;";
                String body = (html == null ? "<html><body>" : "")
                        + (header == null ? "" : "<img src=\"cid:email-header-banner\" style=\"" + imageStyle + "\" alt=\"Email header banner\"><br>")
                        + (html == null ? "<p>" + text + "</p>" : html)
                        + (footer == null ? "" : "<img src=\"cid:email-footer-banner\" style=\"" + imageStyle + "\" alt=\"Email footer banner\">")
                        + (html == null ? "</body></html>" : "");
                if (html == null) helper.setText(text, body);
                else helper.setText(body, true);
                if (header != null) helper.addInline("email-header-banner", header.source(), header.contentType());
                if (footer != null) helper.addInline("email-footer-banner", footer.source(), footer.contentType());
            }
            sender.send(message);
            return new TestResult(true, null);
        } catch (MailAuthenticationException ex) {
            log.warn("SMTP authentication failed");
            return new TestResult(false, "authentication");
        } catch (MailException | MessagingException ex) {
            log.warn("SMTP delivery failed: {}", ex.getClass().getSimpleName());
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
