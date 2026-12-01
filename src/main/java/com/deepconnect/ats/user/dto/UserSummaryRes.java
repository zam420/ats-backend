package com.deepconnect.ats.user.dto;

import com.deepconnect.ats.user.model.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSummaryRes {
    
    private String id;
    private String name;
    private String email;

    public static UserSummaryRes from(User user) {
        if (user == null) return null;
        return UserSummaryRes.builder()
                .id(user.getPublicId())
                .name(user.getName())
                .email(user.getEmail())
                .build();
    }
}
