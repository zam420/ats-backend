package com.deepconnect.ats.jobapplication.model;

import java.time.LocalDateTime;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.Length;

import com.deepconnect.ats.common.model.BaseEntity;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.user.model.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationDecision;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "job_application", uniqueConstraints = @UniqueConstraint(columnNames = {"job_position_id", "email"}))
@Getter
@Setter
@NoArgsConstructor
public class JobApplication extends BaseEntity {

    @Column(name = "job_position_id", nullable = false)
    @NotNull(message = "{field.jobApplication.jobPosition}{validation.notBlank}")
    private Long jobPositionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id", insertable = false, updatable = false)
    private JobPosition jobPosition;

    @Column(name = "job_position_public_id", nullable = false, length = 12, updatable = false)
    private String jobPositionPublicId; // Public URL identifier

    /*The ID of the recruitment pipeline stage the application is currently in.
    It can be null when a closed application's stage was later deleted.
    */
    @Column(name = "recruitment_pipeline_stage")
    private Long recruitmentPipelineStage;

    @Column(name = "stage_entered_at")
    private LocalDateTime stageEnteredAt;

    @Column(name = "evaluations_initialized", nullable = false)
    private boolean evaluationsInitialized;

    @Column(name = "evaluation_plan_version")
    private Integer evaluationPlanVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_evaluation", nullable = false, length = 30)
    private AIEvaluationType aiEvaluation = AIEvaluationType.NONE;

    @Column(name = "ai_evaluation_reason", columnDefinition = "TEXT")
    private String aiEvaluationReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "evaluation_decision", length = 30)
    private CandidateEvaluationDecision evaluationDecision;

    @Column(name = "evaluations_completed", nullable = false)
    private boolean evaluationsCompleted;

    @Column(name = "evaluations_completed_at")
    private Instant evaluationsCompletedAt;

    @Column(name = "is_evaluation_decision_pending", nullable = false)
    private boolean evaluationDecisionPending;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluationDecisionPendingOnUserId", referencedColumnName = "id", insertable = false, updatable = false)
    private User evaluationDecisionPendingOnUser;

    @Column(name = "evaluationDecisionPendingOnUserId", nullable = true)
    private Long evaluationDecisionPendingOnUserId;

    @Column(name = "evaluationDecisionPendingOnUserPublicId", nullable = true)
    private String evaluationDecisionPendingOnUserPublicId;

    @Column(name = "evaluation_decision_pending_on_user_name")
    private String evaluationDecisionPendingOnUserName;

    public void setEvaluationDecision(CandidateEvaluationDecision decision) {
        this.evaluationDecision = decision;
        if (decision != null) {
            evaluationDecisionPending = false;
            evaluationDecisionPendingOnUserId = null;
            evaluationDecisionPendingOnUserPublicId = null;
            evaluationDecisionPendingOnUserName = null;
        }
    }

    @Column(nullable = false)
    private boolean closed;

    @Enumerated(EnumType.STRING)
    @Column(name = "application_close_type", length = 30)
    private JobApplicationCloseType applicationCloseType;

    @Column(name = "closed_reason", length = 2000)
    @Length(max = 2000, message = "{field.jobApplication.closedReason}{validation.lengthMax}")
    private String closedReason;

    @Column(name = "consider_for_other_openings")
    private Boolean considerForOtherOpenings;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "on_boarded_date_time")
    private LocalDateTime onBoardedDateTime;

    @Column(name = "is_onboarded", nullable = false)
    private boolean onboarded;

    public void setOnBoardedDateTime(LocalDateTime onBoardedDateTime) {
        this.onBoardedDateTime = onBoardedDateTime;
        if (onBoardedDateTime != null) onboarded = true;
    }

    @Transient
    @JsonIgnore
    public boolean isConcluded() {
        return closed || onboarded;
    }

    @Column(name = "closed_at_stage_name", length = 30)
    @Length(max = 30, message = "{field.jobApplication.closedAtStageName}{validation.lengthMax}")
    private String closedAtStageName;

    @Column(name = "closed_at_stage_type", length = 30)
    @Length(max = 30, message = "{field.jobApplication.closedAtStageType}{validation.lengthMax}")
    private String closedAtStageType;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closedByUserId", referencedColumnName = "id", insertable = false, updatable = false)
    private User closedByUser; // The user who closed this record

    @Column(name = "closedByUserId", nullable = true)
    private Long closedByUserId;

    @Column(name = "closedByUserPublicId", nullable = true)
    private String closedByUserPublicId; // Denormalized for quick access

    @JsonIgnore
    @Column(name = "candidate_user_id")
    private Long candidateUserId;

    @Column(name = "first_name", nullable = false, length = 50)
    @NotBlank(message = "{field.jobApplication.firstName}{validation.notBlank}")
    @Length(max = 50, message = "{field.jobApplication.firstName}{validation.lengthMax}")
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 50)
    @NotBlank(message = "{field.jobApplication.lastName}{validation.notBlank}")
    @Length(max = 50, message = "{field.jobApplication.lastName}{validation.lengthMax}")
    private String lastName;

    @Column(name = "preferred_name", length = 50)
    @Length(max = 50, message = "{field.jobApplication.preferredName}{validation.lengthMax}")
    private String preferredName;

    @JsonIgnore
    public String getName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }

    @Column(nullable = false, length = 100)
    @NotBlank(message = "{field.jobApplication.email}{validation.notBlank}")
    @Email(message = "{field.jobApplication.email}{validation.email}")
    @Length(min = 7, max = 100, message = "{field.jobApplication.email}{validation.length}")
    private String email;

    @Column(name = "country_code", nullable = false, length = 10)
    @NotBlank(message = "{field.jobApplication.countryCode}{validation.notBlank}")
    @Length(max = 10, message = "{field.jobApplication.countryCode}{validation.lengthMax}")
    private String countryCode;

    @Column(name = "phone_number", nullable = false, length = 40)
    @NotBlank(message = "{field.jobApplication.phoneNumber}{validation.notBlank}")
    @Length(max = 40, message = "{field.jobApplication.phoneNumber}{validation.lengthMax}")
    private String phoneNumber;

    @Column(name = "current_location", nullable = false, length = 200)
    @NotBlank(message = "{field.jobApplication.currentLocation}{validation.notBlank}")
    @Length(max = 200, message = "{field.jobApplication.currentLocation}{validation.lengthMax}")
    private String currentLocation;

    @Column(name = "resume_path", nullable = false, length = 255)
    @NotBlank(message = "{field.jobApplication.resumePath}{validation.notBlank}")
    @Length(max = 255, message = "{field.jobApplication.resumePath}{validation.lengthMax}")
    private String resumePath;

    @Column(name = "resume_name", nullable = false, length = 255)
    @NotBlank(message = "{field.jobApplication.resumeName}{validation.notBlank}")
    @Length(max = 255, message = "{field.jobApplication.resumeName}{validation.lengthMax}")
    private String resumeName;
    
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    
}
