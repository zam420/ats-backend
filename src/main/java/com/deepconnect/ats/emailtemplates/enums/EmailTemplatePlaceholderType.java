package com.deepconnect.ats.emailtemplates.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import lombok.Getter;

@Getter
public enum EmailTemplatePlaceholderType implements LocalizedBaseExtendedEnum {
    CANDIDATE_NAME(0, "candidateName"),
    JOB_POSITION_TITLE(1, "jobPositionTitle"),
    BRAND_NAME(2, "brandName"),
    SENDER_NAME(3, "senderName"),
    JOB_OWNER_NAME(4, "jobOwnerName"),
    ONLINE_EVALUATION_LINK(5, "onlineEvaluationLink"),
    EVALUATION_TIME(6, "evaluationTime"),
    ONSITE_EVALUATION_LOCATION(7, "onsiteEvaluationLocation"),
    ACCOUNT_ACTIVATION_CODE(8, "accountActivationCode"),
    INVITATION_LINK(9, "invitationLink"),
    PASSWORD_RESET_CODE(10, "passwordResetCode"),
    PASSWORD_RESET_VALIDATION_PERIOD(11, "passwordResetValidationPeriod"),
    USER_NAME(12, "userName"),
    USER_INVITATION_VALIDATION_PERIOD(13, "userInvitationValidationPeriod");

    private final Integer id;
    private final String key;

    EmailTemplatePlaceholderType(int id, String key) {
        this.id = id;
        this.key = "enums.emailTemplatePlaceholderType." + key;
    }

    @Override
    public String getCode() {
        return name();
    }
}
