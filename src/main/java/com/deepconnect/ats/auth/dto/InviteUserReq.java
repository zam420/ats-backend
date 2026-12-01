package com.deepconnect.ats.auth.dto;

import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.NotNull;
import com.deepconnect.ats.rbac.enums.RoleType;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data 
@AllArgsConstructor 
public class InviteUserReq {

    @NotBlank(message = "{field.user.firstName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.firstName}{validation.length}")
    private String firstName;

    @NotBlank(message = "{field.user.lastName}{validation.notBlank}")
    @Length(min = 2, max = 50, message = "{field.user.lastName}{validation.length}")
    private String lastName;

    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Email(message = "{field.user.email}{validation.email}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    private String email;

    @NotNull(message = "{field.user.role}{validation.notBlank}")
    private RoleType role;

    private String tenantId;
    
}
