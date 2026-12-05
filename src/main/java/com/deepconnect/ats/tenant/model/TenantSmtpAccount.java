package com.deepconnect.ats.tenant.model;

import com.deepconnect.ats.tenant.enums.SmtpSecurityType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Length;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "tenant_smtp_account", uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "username"}))
@Getter
@Setter
public class TenantSmtpAccount {
    @Id
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(nullable = false, length = 255)
    private String host;

    @Column(nullable = false)
    private Integer port;

    @Column(nullable = false, length = 50)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SmtpSecurityType security;

    @Column(name = "password_encrypted", nullable = false, length = 1500)
    private String passwordEncrypted;

    @PrePersist
    void assignId() {
        if (id == null) id = UUID.randomUUID().toString();
    }
}
