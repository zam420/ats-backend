package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateTestReq;
import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.repo.EmailTemplateRepository;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.tenant.repo.TenantRepository;
import com.deepconnect.ats.tenant.service.TenantSmtpTestService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class EmailTemplateTestService {
    private final EmailTemplateRepository templates;
    private final EmailTemplateAccessService access;
    private final TenantRepository tenants;
    private final TenantSmtpTestService smtpTests;

    @Transactional(readOnly = true)
    public TenantSmtpTestService.TestResult test(String id, EmailTemplateTestReq request) {
        var user = AuthService.getLoggedInUser();
        EmailTemplate template = templates.findByDeactivatedFalseAndPublicId(id)
                .orElseThrow(() -> new IllegalArgumentException("Email template not found"));
        if (Boolean.TRUE.equals(template.getIsPublicForAll())) {
            if (!user.hasPermission(PermissionType.EMAIL_TEMPLATE_SYSTEM_ADMIN))
                throw new AccessDeniedException("Cannot edit this system template");
        } else {
            if (!user.hasPermission(PermissionType.EMAIL_TEMPLATE_EDIT)
                    || !Objects.equals(user.getTenantId(), template.getTenantId()))
                throw new AccessDeniedException("Cannot edit this email template");
            access.assertWriteAccess(user, template);
        }
        if (template.getEmailTemplateType() != null && template.getEmailTemplateType().requiresAdmin()
                && !user.hasPermission(PermissionType.EMAIL_TEMPLATE_ADMIN))
            throw new AccessDeniedException("Cannot edit this email template type");
        var tenant = tenants.findByDeactivatedFalseAndId(user.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        return smtpTests.testEmailTemplate(tenant, request.getFromEmailAddress(), request.getSubject(), request.getContent());
    }
}
