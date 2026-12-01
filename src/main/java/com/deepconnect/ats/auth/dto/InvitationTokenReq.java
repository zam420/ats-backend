package com.deepconnect.ats.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@AllArgsConstructor 
@NoArgsConstructor
public class InvitationTokenReq{

    @NotBlank(message = "{field.user.invitationToken}{validation.notBlank}")
    private String token;

}
