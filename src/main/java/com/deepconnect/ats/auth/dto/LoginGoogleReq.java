package com.deepconnect.ats.auth.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;

@Data
public class LoginGoogleReq {

    @NotBlank(message = "{field.user.authToken}{validation.notBlank}")
    private String token;

}
