package com.deepconnect.ats.emailtemplates.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.hibernate.validator.constraints.Length;

@Data
public class EmailTemplateTestReq {
    @NotBlank
    @Email
    @Length(max = 50)
    private String fromEmailAddress;

    @NotBlank
    @Length(max = 255)
    private String subject;

    @NotBlank
    @Length(max = 10000)
    private String content;
}
