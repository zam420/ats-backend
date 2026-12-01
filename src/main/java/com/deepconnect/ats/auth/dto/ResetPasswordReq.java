package com.deepconnect.ats.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResetPasswordReq {

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Email(message = "{field.user.email}{validation.email}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    private String email;

    @NotBlank(message = "{field.user.resetCode}{validation.notBlank}")
    private String resetCode;

    @NotBlank(message = "{field.user.newPassword}{validation.notBlank}")
    @Length(min = 8, max = 20, message = "{field.user.newPassword}{validation.length}")
    private String newPassword;
}
