package com.deepconnect.ats.user.dto;

import lombok.Data;
import com.deepconnect.ats.rbac.enums.RoleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

    @NotNull(message = "{field.user.role}{validation.notBlank}")
    private RoleType role;

}
