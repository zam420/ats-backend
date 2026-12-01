package com.deepconnect.ats.auth.dto;

import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.NoArgsConstructor;
import lombok.Data;

@Data
@NoArgsConstructor
public class LoginReq {

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Email(message = "{field.user.email}{validation.email}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    private String email;

    @NotBlank(message = "{field.user.password}{validation.notBlank}")
    @Length(min = 8, max = 20, message = "{field.user.password}{validation.length}")
    private String password;
    
    // When true the refresh token lives for jwt.rememberMeRefreshExpirationMs instead of the default
    private boolean rememberMe;

    public LoginReq(String email, String password) {
        this.email = email;
        this.password = password;
    }
}
