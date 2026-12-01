package com.deepconnect.ats.dto;

import lombok.Data;

@Data
public class ChangeUserStatusReq {
    private String id;
    private Integer status;
}
