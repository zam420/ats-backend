package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.tenant.dto.TenantSmtpReq;
import com.deepconnect.ats.tenant.dto.TenantSmtpTestReq;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.model.TenantSmtpAccount;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantSmtpTestServiceTest {
    private final TenantRepository repository = mock(TenantRepository.class);
    private final TenantSmtpSecret secrets = mock(TenantSmtpSecret.class);
    @TempDir Path root;
    private TenantSmtpTestService service;
    private final JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
    private final JavaMailSender systemSender = mock(JavaMailSender.class);
    private final LoggedInUserDetails user = new LoggedInUserDetails(
            1L, 2L, "user-id", "recipient@example.test", "user", false, false, List.of());

    @BeforeEach
    void setUp() {
        service = spy(new TenantSmtpTestService(repository, new TenantAccessService(), secrets,
                new TenantLogoStorage(root.toString()), systemSender));
        ReflectionTestUtils.setField(service, "systemDefaultEmail", "system@example.test");
    }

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

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void testEmailUsesSelectedSavedAndDraftBanners(boolean headerEnabled, boolean footerEnabled) throws Exception {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(2L);
        String headerName = "12345678-1234-1234-1234-123456789abc.png";
        Path directory = Files.createDirectories(root.resolve("tenant-logos"));
        Path headerPath = directory.resolve(headerName);
        ImageIO.write(new BufferedImage(500, 200, BufferedImage.TYPE_INT_RGB), "png", headerPath.toFile());
        tenant.setEmailHeaderBannerPath(headerName);
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        doReturn(sender).when(service).createSender();
        when(sender.getJavaMailProperties()).thenReturn(new Properties());
        when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        byte[] footerBytes = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"500\" height=\"200\"></svg>".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile footer = new MockMultipartFile("emailFooterBanner", "footer.svg", "image/svg+xml", footerBytes);
        TenantSmtpTestReq test = new TenantSmtpTestReq();
        test.setAccount(request());
        test.setEmailHeaderBannerEnabled(headerEnabled);
        test.setEmailFooterBannerEnabled(footerEnabled);
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testForTenant("tenant", test, null, footer).sent());
        }
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(message.capture());
        message.getValue().saveChanges();
        List<Part> parts = new ArrayList<>();
        collectParts(message.getValue(), parts);
        List<Part> headerParts = parts.stream().filter(p -> hasContentId(p, "<email-header-banner>")).toList();
        List<Part> footerParts = parts.stream().filter(p -> hasContentId(p, "<email-footer-banner>")).toList();
        assertEquals(headerEnabled ? 1 : 0, headerParts.size());
        assertEquals(footerEnabled ? 1 : 0, footerParts.size());
        if (headerEnabled) {
            assertTrue(headerParts.get(0).isMimeType("image/png"));
            assertArrayEquals(Files.readAllBytes(headerPath), headerParts.get(0).getInputStream().readAllBytes());
        }
        if (footerEnabled) {
            assertTrue(footerParts.get(0).isMimeType("image/svg+xml"));
            assertArrayEquals(footerBytes, footerParts.get(0).getInputStream().readAllBytes());
        }
        if (headerEnabled || footerEnabled) {
            String html = (String) parts.stream().filter(p -> isMimeType(p, "text/html")).findFirst().orElseThrow().getContent();
            int content = html.indexOf("This is a test of your configured email account.");
            assertTrue(content >= 0);
            if (headerEnabled) assertTrue(html.indexOf("cid:email-header-banner") < content);
            if (footerEnabled) assertTrue(html.indexOf("cid:email-footer-banner") > content);
            assertTrue(html.contains("max-width:600px;max-height:250px"));
        } else {
            assertTrue(parts.stream().anyMatch(p -> isMimeType(p, "text/plain")));
        }
    }

    @Test
    void missingRemovedOrInvalidEnabledBannersAreRejectedWithoutSending() {
        Tenant tenant = new Tenant();
        tenant.setOwnerId(2L);
        tenant.setEmailHeaderBannerPath("12345678-1234-1234-1234-123456789abc.png");
        when(repository.findByDeactivatedFalseAndPublicId("tenant")).thenReturn(Optional.of(tenant));
        TenantSmtpTestReq test = new TenantSmtpTestReq();
        test.setAccount(request());
        test.setEmailHeaderBannerEnabled(true);
        test.setRemoveEmailHeaderBanner(true);
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertThrows(IllegalArgumentException.class, () -> service.testForTenant("tenant", test, null, null));
            test.setRemoveEmailHeaderBanner(false);
            MockMultipartFile invalid = new MockMultipartFile("emailHeaderBanner", "bad.svg", "image/svg+xml",
                    "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"500\" height=\"200\"><script/></svg>".getBytes(StandardCharsets.UTF_8));
            assertThrows(IllegalArgumentException.class, () -> service.testForTenant("tenant", test, invalid, null));
            tenant.setEmailHeaderBannerPath(null);
            assertThrows(IllegalArgumentException.class, () -> service.testForTenant("tenant", test, null, null));
        }
        verifyNoInteractions(sender);
    }

    @Test
    void currentBrandUsesNewUploadInsteadOfSavedBanner() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setEmailHeaderBannerPath("12345678-1234-1234-1234-123456789abc.png");
        when(repository.findByDeactivatedFalseAndId(user.getTenantId())).thenReturn(Optional.of(tenant));
        doReturn(sender).when(service).createSender();
        when(sender.getJavaMailProperties()).thenReturn(new Properties());
        when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        byte[] image = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"500\" height=\"200\"></svg>".getBytes(StandardCharsets.UTF_8);
        var upload = new MockMultipartFile("emailHeaderBanner", "new.svg", "image/svg+xml", image);
        var test = new TenantSmtpTestReq();
        test.setAccount(request());
        test.setEmailHeaderBannerEnabled(true);
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testForCurrentBrand(test, upload, null).sent());
        }
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(message.capture());
        message.getValue().saveChanges();
        List<Part> parts = new ArrayList<>();
        collectParts(message.getValue(), parts);
        Part inline = parts.stream().filter(p -> hasContentId(p, "<email-header-banner>")).findFirst().orElseThrow();
        assertTrue(inline.isMimeType("image/svg+xml"));
        assertArrayEquals(image, inline.getInputStream().readAllBytes());
        assertFalse(Files.exists(root.resolve("tenant-logos")));
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void templateTestUsesTenantSmtpAndSavedEnabledBannersAroundUnchangedHtml(boolean headerEnabled, boolean footerEnabled) throws Exception {
        Tenant tenant = new Tenant();
        var account = new TenantSmtpAccount();
        account.setHost("smtp.example.test");
        account.setPort(465);
        account.setUsername("sender@example.test");
        account.setPasswordEncrypted("encrypted");
        account.setSecurity(SmtpSecurityType.TLS);
        tenant.getSmtpAccounts().add(account);
        Path directory = Files.createDirectories(root.resolve("tenant-logos"));
        String header = "12345678-1234-1234-1234-123456789abc.png";
        String footer = "12345678-1234-1234-1234-123456789def.jpg";
        Files.write(directory.resolve(header), new byte[] {1, 2, 3});
        Files.write(directory.resolve(footer), new byte[] {4, 5, 6});
        tenant.setEmailHeaderBannerEnabled(headerEnabled);
        tenant.setEmailFooterBannerEnabled(footerEnabled);
        tenant.setEmailHeaderBannerPath(header);
        tenant.setEmailFooterBannerPath(footer);
        when(secrets.decrypt("encrypted")).thenReturn("password");
        doReturn(sender).when(service).createSender();
        when(sender.getJavaMailProperties()).thenReturn(new Properties());
        when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        String html = "<h1>Draft</h1><p>Hello {{CANDIDATE_NAME}} &amp; welcome.</p>";
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testEmailTemplate(tenant, "SENDER@example.test", "Draft subject", html).sent());
            assertTrue(service.sendEmailTemplate(tenant, "invitee@example.test", "SENDER@example.test", "Draft subject", html).sent());
        }
        verify(sender, times(2)).setPassword("password");
        verify(sender, times(2)).setHost("smtp.example.test");
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender, times(2)).send(message.capture());
        assertEquals("recipient@example.test", message.getAllValues().get(0).getAllRecipients()[0].toString());
        MimeMessage invitation = message.getAllValues().get(1);
        invitation.saveChanges();
        assertEquals("Draft subject", invitation.getSubject());
        assertEquals("sender@example.test", invitation.getFrom()[0].toString());
        assertEquals("invitee@example.test", invitation.getAllRecipients()[0].toString());
        assertEquals(1, invitation.getAllRecipients().length);
        List<Part> parts = new ArrayList<>();
        collectParts(invitation, parts);
        String result = (String) parts.stream().filter(p -> isMimeType(p, "text/html")).findFirst().orElseThrow().getContent();
        assertTrue(result.contains(html));
        if (headerEnabled) assertTrue(result.indexOf("cid:email-header-banner") < result.indexOf(html));
        else assertFalse(result.contains("cid:email-header-banner"));
        if (footerEnabled) assertTrue(result.indexOf("cid:email-footer-banner") > result.indexOf(html));
        else assertFalse(result.contains("cid:email-footer-banner"));
        if (headerEnabled || footerEnabled) assertTrue(result.contains("max-width:600px;max-height:250px"));
        assertEquals(headerEnabled, parts.stream().anyMatch(p -> hasContentId(p, "<email-header-banner>")));
        assertEquals(footerEnabled, parts.stream().anyMatch(p -> hasContentId(p, "<email-footer-banner>")));
    }

    @Test
    void invitationSkipsAbsentBannersAndReportsDeliveryFailure() {
        Tenant tenant = new Tenant();
        tenant.setEmailHeaderBannerEnabled(true);
        tenant.setEmailFooterBannerEnabled(true);
        when(systemSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailAuthenticationException("failure")).when(systemSender).send(any(MimeMessage.class));
        var result = service.sendEmailTemplate(tenant, "invitee@example.test", "system@example.test", "Subject", "<p>Body</p>");
        assertFalse(result.sent());
        assertEquals("authentication", result.reason());
    }

    @Test
    void templateTestUsesSystemSenderAndRejectsUnconfiguredSenders() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setEmailHeaderBannerPath("12345678-1234-1234-1234-123456789abc.png");
        when(systemSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        String html = "<p>Body {{BRAND_NAME}}</p>";
        try (MockedStatic<AuthService> auth = mockStatic(AuthService.class)) {
            auth.when(AuthService::getLoggedInUser).thenReturn(user);
            assertTrue(service.testEmailTemplate(tenant, "system@example.test", "Subject", html).sent());
            assertThrows(IllegalArgumentException.class,
                    () -> service.testEmailTemplate(tenant, "other@example.test", "Subject", html));
        }
        ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(systemSender).send(message.capture());
        message.getValue().saveChanges();
        assertEquals(html, message.getValue().getContent());
        verifyNoInteractions(secrets);
    }

    private static void collectParts(Part part, List<Part> parts) throws Exception {
        parts.add(part);
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) collectParts(multipart.getBodyPart(i), parts);
        }
    }

    private static boolean hasContentId(Part part, String expected) {
        try {
            String[] ids = part.getHeader("Content-ID");
            return ids != null && ids.length > 0 && expected.equals(ids[0]);
        } catch (jakarta.mail.MessagingException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean isMimeType(Part part, String type) {
        try {
            return part.isMimeType(type);
        } catch (jakarta.mail.MessagingException e) {
            throw new AssertionError(e);
        }
    }
}
