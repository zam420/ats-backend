package com.deepconnect.ats.user.dto;

import java.time.LocalDate;
import org.hibernate.validator.constraints.Length;

import org.springframework.format.annotation.DateTimeFormat;

import com.deepconnect.ats.dto.AtsPageQuery;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserSearchQuery extends AtsPageQuery {

    @Length(max = 50, message = "{field.user.userName}{validation.lengthMax}")
    private String name;
    
    @Length(max = 50, message = "{field.user.email}{validation.lengthMax}")
    private String email;

    @Length(max = 8, message = "{field.user.role}{validation.lengthMax}")
    private String role;

    @Length(max = 20, message = "{field.user.status}{validation.lengthMax}")
    private String userStatus;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate joinDate;

}
