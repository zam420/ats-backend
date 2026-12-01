package com.deepconnect.ats.user.dto;

import java.time.LocalDateTime;

import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.user.model.User;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@NoArgsConstructor
@AllArgsConstructor
public class UserRes{
    
    private String id;
    private String name;
    private String firstName;
    private String lastName;
    private String email;
    private RoleType role;
    private LocalDateTime joinDate;
    private boolean invitationPending;
    private boolean locked;
    private boolean deactivated;
    private String lockReason;

    public static UserRes from(User user, RoleType role) {
        return new UserRes(user.getPublicId(), user.getName(), user.getFirstName(), user.getLastName(),
                user.getEmail(), role, user.getJoinDate(), user.getInvitationTokenHash() != null,
                Boolean.TRUE.equals(user.getLocked()), Boolean.TRUE.equals(user.getDeactivated()),
                Boolean.TRUE.equals(user.getLocked()) ? user.getLockReason() : null);
    }
}
