package com.deepconnect.ats.tenant.model;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.NotBlank;

import com.deepconnect.ats.common.model.OperatableBaseEntity;
import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.tenant.enums.TenantType;
import com.deepconnect.ats.tenant.enums.SubscriptionTier;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "tenant")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Tenant extends OperatableBaseEntity {

    @Column(nullable = false, length = 100)
    @Length(max = 100, message = "{field.common.name}{validation.lengthMax}")
    @NotBlank(message = "{field.common.name}{validation.notBlank}")
    private String name;

    @Column(nullable = true, length = 300)
    @Length(max = 300, message = "{field.common.description}{validation.lengthMax}")
    private String description;

    @Column(length = 50, unique = true)
    @Length(max = 50, message = "{field.tenant.jobBoardPath}{validation.lengthMax}")
    private String jobBoardPath;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private boolean jobBoardEnabled = false;

    @Column(length = 255)
    private String jobPostingLogoPath;

    @Column(length = 255)
    private String headerLogoPath;

    @Column(length = 255)
    private String bannerPath;

    @Column(length = 255)
    private String emailHeaderBannerPath;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private boolean emailHeaderBannerEnabled = false;

    @Column(length = 255)
    private String emailFooterBannerPath;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private boolean emailFooterBannerEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private SubscriptionTier subscriptionTier = SubscriptionTier.CORE;

    @Column(length = 255)
    private String faviconPath;

    @Column(length = 255)
    private String menubarLogoPath;

    @Column(nullable = false, columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private boolean customizeSidebar = false;

    @Column(length = 255)
    private String loginSidebarPath;

    @OneToMany(mappedBy = "tenant", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("username ASC")
    @Builder.Default
    private List<TenantSmtpAccount> smtpAccounts = new ArrayList<>();

    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean deactivated = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TenantType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ownerId", referencedColumnName = "id", insertable = false, updatable = false)
    private User owner; // By default, the user who created this record. Can be changed.

    @Column(name = "ownerId", nullable = false)
    private Long ownerId;

    @Column(nullable = false)
    private String ownerPublicId;

}
