package com.deepconnect.ats.auth.dto;

import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Length;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@AllArgsConstructor 
@NoArgsConstructor
public class AcceptInvitationReq{
    
    @NotBlank(message = "{field.user.invitationToken}{validation.notBlank}")
    private String token;

    @NotBlank(message = "{field.user.password}{validation.notBlank}")
    @Length(min = 8, max = 20, message = "{field.user.password}{validation.length}")
    private String password;
    
}
