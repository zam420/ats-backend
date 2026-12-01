package com.deepconnect.ats.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor 
public class UnlockUserReq{

    @NotBlank(message = "{field.common.ID}{validation.notBlank}")
    String id;
    
}
