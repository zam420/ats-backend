package com.deepconnect.ats.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;

@Data
@AllArgsConstructor
public class RegisterReq {

    @NotBlank(message = "{field.user.password}{validation.notBlank}")
    @Length(min = 8, max = 20, message = "{field.user.password}{validation.length}")
    private String password;

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Email(message = "{field.user.email}{validation.email}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    private String email;

    @NotBlank(message = "{field.user.firstName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.firstName}{validation.length}")
    private String firstName;

    @NotBlank(message = "{field.user.lastName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.lastName}{validation.length}")
    private String lastName;
}
