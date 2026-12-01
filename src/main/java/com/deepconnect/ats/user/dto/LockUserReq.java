package com.deepconnect.ats.user.dto;

import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Length;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data 
@AllArgsConstructor 
public class LockUserReq{

    @NotBlank(message = "{field.common.ID}{validation.notBlank}")
    String id;

    @Length(max = 500, message = "{field.user.lockReason}{validation.lengthMax}")
    String reason;
    
}
