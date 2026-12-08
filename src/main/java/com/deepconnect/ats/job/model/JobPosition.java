package com.deepconnect.ats.job.model;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import org.hibernate.validator.constraints.Length;
import org.hibernate.validator.constraints.Range;

import java.time.LocalDateTime;
import java.util.List;

import com.deepconnect.ats.user.model.User;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.common.model.OperatableBaseWithTenantEntity;
import com.deepconnect.ats.job.enums.JobEmploymentType;
import com.deepconnect.ats.job.enums.JobExperienceLevelType;
import com.deepconnect.ats.job.enums.JobFunction;
import com.deepconnect.ats.job.enums.JobQuestionsDisplayMode;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.enums.JobWorkArrangementType;
import com.deepconnect.ats.job.enums.CurrencyType;
import com.deepconnect.ats.job.enums.ExpatSponsorshipType;
import com.deepconnect.ats.job.security.JobRichTextSerializer;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

@Entity
@Table(name = "job_position", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"title", "project_id"})
    },
    indexes = {
        @Index(name = "idx_job_position_status", columnList = "status"),
        @Index(name = "idx_job_position_title", columnList = "title"),
        @Index(name = "idx_job_position_owner_id", columnList = "owner_id"),
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobPosition extends OperatableBaseWithTenantEntity {

    @Column(nullable = false, length = 100)
    @NotBlank(message = "{field.job.title}{validation.notBlank}")
    @Length(max = 100, message = "{field.job.title}{validation.lengthMax}")
    private String title;

    @Column(nullable = false, length = 10000, columnDefinition = "TEXT")
    @JsonSerialize(using = JobRichTextSerializer.class)
    @NotBlank(message = "{field.job.description}{validation.notBlank}")
    @Length(max = 10000, message = "{field.job.description}{validation.lengthMax}")
    private String description;

    @Column(name = "short_description", columnDefinition = "TEXT")
    private String shortDescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @NotNull(message = "{field.job.employmentType}{validation.notBlank}")
    private JobEmploymentType employmentType; 

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @NotNull(message = "{field.job.workArrangementType}{validation.notBlank}")
    private JobWorkArrangementType workArrangementType; 

    @Enumerated(EnumType.STRING)
    @Column(name = "expat_sponsorship", nullable = false, length = 50)
    @Builder.Default
    private ExpatSponsorshipType expatSponsorship = ExpatSponsorshipType.NOT_SUPPORTED;

    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @NotNull(message = "{field.job.experienceLevelType}{validation.notBlank}")
    private JobExperienceLevelType experienceLevelType; 

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @NotNull(message = "{field.job.jobFunction}{validation.notBlank}")
    private JobFunction jobFunction;

    //TODO: Later map it to Locations entity in DB (At present, we are using fixed ENUM)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "work_location", nullable = false, columnDefinition = "json")
    @NotEmpty(message = "{field.job.workLocation}{validation.notEmpty}")
    private List<Integer> workLocation;


    /* CONFIGURATION FIELDS */

    // FOR INTERNAL JOB CONFIGURATION

    @Column(name = "min_salary", length = 50)
    @Length(max = 50, message = "{field.job.minSalary} {validation.lengthMax}")
    private String minSalary;

    @Column(name = "max_salary", length = 50)
    @Length(max = 50, message = "{field.job.maxSalary} {validation.lengthMax}")
    private String maxSalary;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_currency", length = 3)
    private CurrencyType salaryCurrency;

    @Column(nullable = false, length = 20)
    @NotBlank(message = "{field.job.requisitionId}{validation.notBlank}")
    @Length(min=4, max = 20, message = "{field.job.requisitionId}{validation.length}")
    private String requisitionId;

    @Column(name = "numOfOpenings", nullable = false, columnDefinition = "int default 1")
    @NotNull(message = "{field.job.numOfOpenings}{validation.notBlank}")
    @Range(min = 1, max = 50, message = "{field.job.numOfOpenings}{validation.range}")
    @Builder.Default
    private Integer numOfOpenings = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "departmentId", referencedColumnName = "id", insertable = false, updatable = false)
    private Department department;

    @Column(name = "departmentId", nullable = false)
    @NotNull(message = "{field.job.department}{validation.notBlank}")
    private Long departmentId;

    @Column(name = "departmentPublicId", nullable = false, length = 12)
    @NotBlank(message = "{field.job.department}{validation.notBlank}")
    private String departmentPublicId;


    // FOR RECRUITERS AND HIRING MANAGERS

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json", nullable = false)
    @NotEmpty(message = "{field.job.recruiters}{validation.notEmpty}")
    private List<String> recruiters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json", nullable = false)
    @NotEmpty(message = "{field.job.hiringManagers}{validation.notEmpty}")
    private List<String> hiringManagers;


    // FOR JOB DISPLAY CONFIGURATION
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private JobQuestionsDisplayMode applicationQuestionsDisplayMode = JobQuestionsDisplayMode.SEPARATE_TABS;

    @Column(name = "application_acknowledgement_template", length = 12)
    private String applicationAcknowledgementTemplate;

    @Column(name = "rejection_template", length = 12)
    private String rejectionTemplate;

    @Column(name = "future_hire_rejection_template", length = 12)
    private String futureHireRejectionTemplate;

    @Column(name = "online_evaluation_invite_template", length = 12)
    private String onlineEvaluationInviteTemplate;

    @Column(name = "onsite_evaluation_invite_template", length = 12)
    private String onsiteEvaluationInviteTemplate;


    /* SCREENING QUESTION FORMS FIELDS */

    @Valid
    @JsonManagedReference("screeningQuestions")
    @OneToMany(mappedBy = "jobPosition", cascade = CascadeType.ALL, orphanRemoval = true)
    @SQLRestriction("active = true")
    private List<JobScreeningQuestion> screeningQuestions;


    /* RECRUITMENT PIPELINE FIELDS */

    @Valid
    @JsonManagedReference("recruitment_pipeline_rounds")
    @OneToMany(mappedBy = "jobPosition", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JobRecruitmentPipelineRound> recruitmentPipelineRounds;

    /* EVALUATION PLAN FIELDS */

    @Valid
    @JsonManagedReference("evaluation_plan_rounds")
    @OneToMany(mappedBy = "jobPosition", cascade = CascadeType.ALL, orphanRemoval = true)
    @SQLRestriction("active = true")
    @OrderBy("order ASC")
    private List<JobEvaluationPlanRound> evaluationPlanRounds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private JobStatus status = JobStatus.DRAFT;

    @Column(columnDefinition = "tinyint(1) default false")
    @Builder.Default
    private Boolean deactivated = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publishedByUserId", referencedColumnName = "id", insertable = false, updatable = false)
    private User publishedByUser; // The user who published this record

    @Column(name = "publishedByUserId", nullable = true)
    private Long publishedByUserId;

    @Column(name = "publishedByUserPublicId", nullable = true)
    private String publishedByUserPublicId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closedByUserId", referencedColumnName = "id", insertable = false, updatable = false)
    private User closedByUser; // The user who published this record

    @Column(name = "closedByUserId", nullable = true)
    private Long closedByUserId;

    @Column(name = "closedByUserPublicId", nullable = true)
    private String closedByUserPublicId;

    @Column(name = "closedAt", nullable = true)
    private LocalDateTime closedAt;

    @Column(name = "publishedAt", nullable = true)
    private LocalDateTime publishedAt;
    
}
