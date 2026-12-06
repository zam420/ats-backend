package com.deepconnect.ats.department.model;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.NotBlank;

import com.deepconnect.ats.common.model.OperatableBaseEntity;
import com.deepconnect.ats.common.model.OperatableBaseWithTenantEntity;
import com.deepconnect.ats.user.model.User;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "department")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Department extends OperatableBaseWithTenantEntity {

    @Column(nullable = false, length = 100)
    @Length(max = 100, message = "{field.common.name}{validation.lengthMax}")
    @NotBlank(message = "{field.common.name}{validation.notBlank}")
    private String name;

    @Column(nullable = true, length = 300)
    @Length(max = 300, message = "{field.common.description}{validation.lengthMax}")
    private String description;

    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean deactivated = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parentDepartmentId", referencedColumnName = "id", insertable = false, updatable = false)
    private Department parentDepartment; 

    @Column(name = "parentDepartmentId", nullable = true)
    private Long parentDepartmentId;

    @Column(nullable = true)
    private String parentDepartmentName; // Denormalized for quick access

    @Column(nullable = true)
    private String parentDepartmentPublicId; // Denormalized for quick access

}
