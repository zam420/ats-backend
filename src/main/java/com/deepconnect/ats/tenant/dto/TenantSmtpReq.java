package com.deepconnect.ats.tenant.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.ToString;
import org.hibernate.validator.constraints.Length;

@Data
public class TenantSmtpReq {
    private String id;

    @NotBlank
    @Length(max = 255)
    private String host;

    @NotNull
    @Min(1)
    @Max(65535)
    private Integer port;

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    @Email(message = "{field.user.email}{validation.email}")
    private String username;

    @NotNull
    private SmtpSecurityType security;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    @Length(max = 256)
    private String password;
}
