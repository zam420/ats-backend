package com.deepconnect.ats.emailtemplates.dto;

import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.hibernate.validator.constraints.Length;

import java.util.Set;

@Data
public class EmailTemplateReq {

    private String id;

    @Length(max = 100, message = "{field.emailTemplate.name}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.name}{validation.notBlank}")
    private String name;

    @Length(max = 300, message = "{field.emailTemplate.description}{validation.lengthMax}")
    private String description;

    @Length(max = 255, message = "{field.emailTemplate.subject}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.subject}{validation.notBlank}")
    private String subject;

    @Length(max = 10000, message = "{field.emailTemplate.content}{validation.lengthMax}")
    @NotBlank(message = "{field.emailTemplate.content}{validation.notBlank}")
    private String content;

    @NotBlank(message = "{field.emailTemplate.fromEmailAddress}{validation.notBlank}")
    @Length(min = 7, max = 50, message = "{field.emailTemplate.fromEmailAddress}{validation.length}")
    @Email(message = "{field.emailTemplate.fromEmailAddress}{validation.email}")
    private String fromEmailAddress;

    @NotNull(message = "{field.emailTemplate.templateType}{validation.notBlank}")
    private EmailTemplateType emailTemplateType;

    private Boolean isDefaultSystemTemplate;
    private Boolean isDefaultBrandTemplate;

    private Boolean isPublic;

    private Boolean isSystemTemplate;

    private Set<String> sharedWithUserIds;

    private String ownerId;
    
}
