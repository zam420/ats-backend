package com.deepconnect.ats.user.model;

import com.deepconnect.ats.common.model.BaseWithTenantEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.Length;

import java.time.LocalDateTime;

@Getter 
@Setter
@Entity
@Table(name = "rbac_user")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseWithTenantEntity {

    @Column(nullable = true, length = 50)
    @Length(min = 2, max = 50, message = "{field.user.firstName}{validation.length}")
    private String firstName;

    @Column(nullable = true, length = 50)
    @Length(min = 2, max = 50, message = "{field.user.lastName}{validation.length}")
    private String lastName;

    @Column(nullable = false, unique = true, length = 50)
    @NotBlank(message = "{field.user.email}{validation.notBlank}")
    @Length(min = 7, max = 50, message = "{field.user.email}{validation.length}")
    @Email(message = "{field.user.email}{validation.email}")
    private String email;

    @Column(length = 30)
    @Length(min = 4, max = 30, message = "{field.user.phone}{validation.length}")
    private String phone;

    @JsonIgnore
    @Column(length = 256)
    @Length(min = 8, max = 64, message = "{field.user.password}{validation.length}")
    private String password;

    @JsonIgnore
    private String salt;

    @Column(nullable = false)
    @Builder.Default
    private Integer type = 0;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime joinDate;

    @JsonIgnore
    public String getName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }

    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean deactivated = false;

    // Indicates whether the user is locked or unlocked. A locked user cannot be authenticated
    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean locked = false;

    // Indicates whether the user's credentials (password) has expired. Expired credentials prevent authentication.
    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean credentialsExpired = false;

    // Indicates whether the user logged in via Google account
    @JsonIgnore
    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean isGoogleLogin = false;

    @JsonIgnore
    private String activationCode;

    @JsonIgnore
    @Column(length = 64, unique = true)
    private String invitationTokenHash;

    @JsonIgnore
    private LocalDateTime invitationExpiresAt;

    @JsonIgnore
    @Column(nullable = true)
    private LocalDateTime activationCodeSentDateTime;

    @JsonIgnore
    private String passwordResetCode;

    @JsonIgnore
    @Column(nullable = true)
    private LocalDateTime passwordResetCodeSentDateTime;

    @JsonIgnore
    private LocalDateTime creationDateTime;

    @JsonIgnore
    @Column(nullable = true)
    private LocalDateTime activationDateTime;

    @JsonIgnore
    @Column(nullable = true)
    private LocalDateTime lockedDateTime;

    @JsonIgnore
    @Column(nullable = true)
    private LocalDateTime modifiedDateTime; // last modified

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lockedByUserId", referencedColumnName = "id", insertable = false, updatable = false)
    private User lockedByUser; // The user who locked this record

    @Column(name = "lockedByUserId", nullable = true)
    private Long lockedByUserId;

    @Column(nullable = true)
    private String lockedByUserName; // Denormalized for quick access

    @JsonIgnore
    @Column(length = 500)
    @Length(max = 500, message = "{field.user.lockReason}{validation.lengthMax}")
    private String lockReason;

}
