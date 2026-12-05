package com.deepconnect.ats.emailtemplates.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import lombok.Getter;

import java.util.List;

import static com.deepconnect.ats.emailtemplates.enums.EmailTemplatePlaceholderType.*;

@Getter
public enum EmailTemplateType implements LocalizedBaseExtendedEnum {
    APPLICATION_ACKNOWLEDGEMTN(0, "applicationAcknowledgement"),
    REJECTION(1, "rejection"),
    ONLINE_EVALUATION_INVITE(2, "onlineEvaluationInvite"),
    ONSITE_EVALUATION_INVITE(3, "onsiteEvaluationInvite"),
    USER_INVITATION(4, "userInvitation"),
    PASSWORD_RESET(5, "passwordReset"),
    CANDIDATE_ACCOUNT_ACTIVATION(6, "candidateAccountActivation");

    private final Integer id;
    private final String key;

    EmailTemplateType(int id, String key) {
        this.id = id;
        this.key = "enums.emailTemplateType." + key;
    }

    @Override
    public String getCode() {
        return name();
    }

    public List<EmailTemplatePlaceholderType> getRequiredPlaceholders() {
        return switch (this) {
            case USER_INVITATION -> List.of(INVITATION_LINK);
            case PASSWORD_RESET -> List.of(PASSWORD_RESET_CODE, PASSWORD_RESET_VALIDATION_PERIOD);
            case CANDIDATE_ACCOUNT_ACTIVATION -> List.of(ACCOUNT_ACTIVATION_CODE);
            default -> List.of();
        };
    }

    public boolean requiresAdmin() {
        return !getRequiredPlaceholders().isEmpty();
    }
}
