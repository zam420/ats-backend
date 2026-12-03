package com.deepconnect.ats.tenant.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.ToString;
import org.hibernate.validator.constraints.Length;

@Data
public class TenantSmtpReq {
    @NotBlank
    @Length(max = 255)
    private String host;

    @NotNull
    @Min(1)
    @Max(65535)
    private Integer port;

    @NotBlank
    @Email
    @Pattern(regexp = "[^\\s@]+@[^\\s@]+")
    @Length(max = 255)
    private String username;

    @NotBlank
    @Pattern(regexp = "STARTTLS|TLS|NONE")
    private String security;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    @Length(max = 256)
    private String password;
}
