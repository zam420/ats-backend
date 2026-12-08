package com.deepconnect.ats.common.enums;

import lombok.Getter;

@Getter
public enum CustomExceptionType {
    TEST_CUSTOM("testcustom"),
    TEST_CUSTOM_WITH_ARGS("customwithargs"),
    INTERNAL_SERVER_ERROR("internalServerError"),
    GOOGLE_CONNECTION_ERROR("googleConnectionError"),
        
    AUTH_INVALID("authInvalid"),
    AUTH_INVALID_TOKEN("authInvalidToken"),
    AUTH_INVALID_API_KEY("authInvalidAPIKey"),
    AUTH_INVALID_ACTIVATION_CODE("authInvalidActivationCode"),
    AUTH_INVALID_INVITATION_TOKEN("authInvalidInvitationToken"),
    AUTH_EXPIRED_INVITATION_TOKEN("authExpiredInvitationToken"),
    AUTH_ACCOUNT_LOCKED("authAccountLocked"),
    AUTH_ACCOUNT_NOT_ACTIVATED("authAccountNotActivated"),
    AUTH_GOOGLE_LOGIN_FAILED("authGoogleLoginFailed"),
    AUTH_INVALID_RESET_CODE("authInvalidResetCode"),
    AUTH_RESET_EMAIL_FAILURE("authResetEmailFailure"),
    ACCESS_DENIED("accessDenied"),

    REGISTER_USERNAME_IN_USE("registerUserNameInUse"),
    REGISTER_EMAIL_IN_USE("registerEmailInUse"),
    REGISTER_ACTIVATION_EMAIL_FAILURE("registerActivationEmailFailure"),
    REGISTER_INVITATION_EMAIL_FAILURE("registerInvitationEmailFailure"),

    DUPLICATE_NAME("duplicateName"),
    DUPLICATE_NAME_WITHIN_TENANT("duplicateNameWithinTenant"),
    DEPARTMENT_HAS_CHILDREN("departmentHasChildren"),
    DEPARTMENT_INVALID_PARENT("departmentInvalidParent"),
    DUPLICATE_JOB_BOARD_PATH("duplicateJobBoardPath"),
    INVALID_JOB_BOARD_SETUP("invalidJobBoardSetup"),
    FAVICON_REQUIRED("faviconRequired"),
    MENUBAR_LOGO_REQUIRED("menubarLogoRequired"),
    SMTP_PASSWORD_REQUIRED("smtpPasswordRequired"),
    JOB_INVALID_STATUS_TRANSITION("jobInvalidStatusTransition"),
    JOB_APPLICATION_DUPLICATE("jobApplicationDuplicate"),
    JOB_APPLICATION_INVALID("jobApplicationInvalid"),
    JOB_APPLICATION_STALE("jobApplicationStale"),
    JOB_APPLICATION_CLOSED("jobApplicationClosed"),
    JOB_PIPELINE_OCCUPIED_STAGE("jobPipelineOccupiedStage"),
    JOB_PIPELINE_INVALID("jobPipelineInvalid"),
    JOB_PIPELINE_STALE("jobPipelineStale"),
    JOB_EVALUATION_PASS_REQUIRED("jobEvaluationPassRequired"),
    JOB_EVALUATION_DECISION_REQUIRED("jobEvaluationDecisionRequired"),

    EMAIL_TEMPLATE_FROM_NOT_ALLOWED("emailTemplateFromNotAllowed"),
    EMAIL_TEMPLATE_PLACEHOLDERS_REQUIRED("emailTemplatePlaceholdersRequired"),
    VALIDATION_RANGE("validation.range"),
    VALIDATION_MUST_ADD("validation.mustAdd"),
    VALIDATION_MAX_SIZE("validation.maxSize"),
    VALIDATION_LENGTH("validation.length"),
    VALIDATION_LENGTH_MAX("validation.lengthMax"),
    ;

    private final String key;

    CustomExceptionType(String key) {
        this.key = key;
    }
}
