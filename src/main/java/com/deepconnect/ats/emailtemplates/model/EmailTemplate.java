package com.deepconnect.ats.emailtemplates.model;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import com.deepconnect.ats.common.model.OperatableBaseWithTenantEntity;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;

import java.util.List;

import org.hibernate.validator.constraints.Length;

@Entity
@Table(name = "email_template", uniqueConstraints = {
        @UniqueConstraint(name = "uk_email_template_name_tenant_deactivated",
                columnNames = {"name", "tenantId", "deactivated"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailTemplate extends OperatableBaseWithTenantEntity {

    @Column(nullable = false, length = 100)
    @Length(max = 100, message = "{field.emailTemplate.name}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.name}{validation.notBlank}")
    private String name;

    @Column(nullable = true, length = 300)
    @Length(max = 300, message = "{field.emailTemplate.description}{validation.lengthMax}")
    private String description;

    @Column(nullable = false, length = 255)
    @Length(max = 255, message = "{field.emailTemplate.subject}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.subject}{validation.notBlank}")
    private String subject;

    @Column(nullable = false, length = 10000)
    @Length(max = 10000, message = "{field.emailTemplate.content}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.content}{validation.notBlank}")
    private String content;

    @Column(nullable = false, length = 50)
    @NotBlank(message = "{field.emailTemplate.fromEmailAddress}{validation.notBlank}")
    @Length(min = 7, max = 50, message = "{field.emailTemplate.fromEmailAddress}{validation.length}")
    @Email(message = "{field.emailTemplate.fromEmailAddress}{validation.email}")
    private String fromEmailAddress;

    @Enumerated(EnumType.STRING)
    @NotNull(message = "{field.emailTemplate.templateType}{validation.notBlank}")
    @Column(nullable = false, length = 40)
    private EmailTemplateType emailTemplateType;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isDefaultSystemTemplate = false;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isDefaultBrandTemplate = false;

    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean deactivated = false;

    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isPublicForAll = false;//created as template by ATS admins and accessible to all recruiters (or above) for all tenants

    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isPublicForTenant = false;//created as template by Tenant users and accessible to all recruiters (or above) within the tenant

    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isSharedWithinTenant = false;//created by Tenant users and shared with specific users within tenant

    @Valid
    @JsonManagedReference("sharedWithUsers")
    @OneToMany(mappedBy = "emailTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EmailTemplateShare> sharedWithUsers;

}
