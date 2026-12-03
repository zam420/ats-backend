package com.deepconnect.ats.common.enums;

import lombok.Getter;

@Getter
public enum ValidationFieldType {
    PASSWORD("user.password"),
    FIRST_NAME("user.firstName"),
    LAST_NAME("user.lastName"),
    EMAIL("user.email"),
    JOB_REQUISITION_ID("job.requisitionId"),
    JOB_BOARD_PATH("tenant.jobBoardPath"),
    
    RECRUITMENT_PIPELINE_STAGE("recruitmentPipelineRound.fieldDescription"),
    EVALUATION_PLAN_ROUND("evaluationPlanRound.fieldDescription"),
    SCREENING_QUESTION("screeningQuestion.fieldDescription"),
    SCREENING_QUESTION_LABEL("screeningQuestion.label"),
    ;

    private final String key;

    ValidationFieldType(String key) {
        this.key = key;
    }
}
