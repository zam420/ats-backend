package com.deepconnect.ats.job.dto;

import lombok.Data;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.Valid;
import org.hibernate.validator.constraints.Length;
import org.hibernate.validator.constraints.Range;

import com.deepconnect.ats.evaluationplan.dto.EvaluationPlanRoundReqRes;
import com.deepconnect.ats.recruitmentpipeline.dto.RecruitmentPipelineRoundReqRes;
import com.deepconnect.ats.screeningquestionsform.dto.ScreeningQuestionReqRes;
import com.deepconnect.ats.job.enums.JobWorkArrangementType;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Data
public class JobPositionReq {

    private String id;
    
    @NotBlank(message = "{field.job.title}{validation.notBlank}")
    @Length(max = 100, message = "{field.job.title}{validation.lengthMax}")
    private String title;

    @NotBlank(message = "{field.job.description}{validation.notBlank}")
    @Length(max = 10000, message = "{field.job.description}{validation.lengthMax}")
    private String description;

    @NotNull(message = "{field.job.employmentType}{validation.notBlank}")
    private Integer employmentType;

    @NotNull(message = "{field.job.workArrangementType}{validation.notBlank}")
    private Integer workArrangementType;

    private Integer expatSponsorship = 0;

    @NotNull(message = "{field.job.experienceLevelType}{validation.notBlank}")
    private Integer experienceLevelType;

    @NotNull(message = "{field.job.jobFunction}{validation.notBlank}")
    private Integer jobFunction;

    @NotEmpty(message = "{field.job.workLocation}{validation.notEmpty}")
    private List<Integer> workLocation;

    @Length(max = 50, message = "{field.job.minSalary} {validation.lengthMax}")
    private String minSalary;

    @Length(max = 50, message = "{field.job.maxSalary} {validation.lengthMax}")
    private String maxSalary;

    private Integer salaryCurrency;

    @AssertTrue(message = "{validation.remoteOnlyOnsite}")
    @JsonIgnore
    public boolean isValidWorkLocationArrangement() {
        return workLocation == null || workLocation.isEmpty() || !workLocation.stream().allMatch(Integer.valueOf(0)::equals)
                || !JobWorkArrangementType.ONSITE.getId().equals(workArrangementType);
    }

    @NotBlank(message = "{field.job.requisitionId}{validation.notBlank}")
    @Length(min=4, max = 20, message = "{field.job.requisitionId}{validation.length}")
    private String requisitionId;

    @NotNull(message = "{field.job.numOfOpenings}{validation.notBlank}")
    @Range(min = 1, max = 50, message = "{field.job.numOfOpenings}{validation.range}")
    private Integer numOfOpenings;

    @NotBlank(message = "{field.job.department}{validation.notBlank}")
    @Length(max = 100, message = "{field.job.department}{validation.lengthMax}")
    private String department;

    @NotEmpty(message = "{field.job.recruiters}{validation.notEmpty}")
    private List<String> recruiters;

    @NotEmpty(message = "{field.job.hiringManagers}{validation.notEmpty}")
    private List<String> hiringManagers;

    @NotNull(message = "{field.job.applicationQuestionsDisplayMode}{validation.notBlank}")
    private Integer applicationQuestionsDisplayMode;

    @Valid
    private JobAutomatedEmails automatedEmails;

    private List<ScreeningQuestionReqRes> screeningQuestions;

    @NotNull(message = "{field.job.recruitmentPipeline}{validation.notBlank}")
    private List<RecruitmentPipelineRoundReqRes> recruitmentPipelineRounds;

    @NotNull(message = "{field.job.evaluationPlan}{validation.notBlank}")
    private List<EvaluationPlanRoundReqRes> evaluationPlanRounds;

    private String ownerId;

}
