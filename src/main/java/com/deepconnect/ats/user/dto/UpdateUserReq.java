package com.deepconnect.ats.user.dto;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Length;

@Data
public class UpdateUserReq {

    private String id;

    @NotBlank(message = "{field.user.firstName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.firstName}{validation.length}")
    private String firstName;

    @NotBlank(message = "{field.user.lastName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.lastName}{validation.length}")
    private String lastName;

    @NotBlank(message = "{field.user.role}{validation.notBlank}")
    @Length(min = 2, max = 8, message = "{field.user.role}{validation.length}")
    private String role;

}
