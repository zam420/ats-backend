package com.deepconnect.ats.emailtemplates.model;

import jakarta.persistence.*;
import lombok.*;

import com.deepconnect.ats.common.model.BaseEntity;
import com.deepconnect.ats.user.model.User;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * This entity describes many-many intermediate relation for EvaluationPlan and User.
 * Owner of an evaluation plan can share it with other users and this entity describes that relationship.
 * EvaluationPlanShare
 */
@Entity
@Table(name = "email_template_share", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"emailTemplate", "user"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailTemplateShare extends BaseEntity {
    
    @JsonBackReference("sharedWithUsers")
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "emailTemplate", referencedColumnName = "id", nullable = false, insertable = false, updatable = false)
    private EmailTemplate emailTemplate;

    @Column(name = "emailTemplate", nullable = false)
    private Long emailTemplateId;

    @Column(name = "emailTemplatePublicId", nullable = false)
    private String emailTemplatePublicId;

    // Not a parent/child link, so it must not be a second back reference
    @JsonIgnore
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user", referencedColumnName = "id", nullable = false, insertable = false, updatable = false)
    private User user;

    @Column(name = "user", nullable = false)
    private Long userId;

    @Column(name = "userPublicId", nullable = false)
    private String userPublicId;

}

