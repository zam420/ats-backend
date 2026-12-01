package com.deepconnect.ats.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ForgotPasswordReq {

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Email(message = "{field.user.email}{validation.email}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    private String email;
    
}
