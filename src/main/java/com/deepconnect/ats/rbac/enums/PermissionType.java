package com.deepconnect.ats.rbac.enums;

public enum PermissionType {

    TENANT_SYSTEM_ADMIN("clnsa"),
    TENANT_ADMIN("clna"),
    TENANT_EDIT_OWN("clncure"),

    DEPARTMENT_ADMIN("dpta"),
    DEPARTMENT_CREATE("dptc"),
    DEPARTMENT_EDIT("dpte"),
    DEPARTMENT_SEARCH("dpts"),

    DASHBOARD_HRA("dashhra"),
    DASHBOARD_RECRUITER("dashrec"),
    DASHBOARD_HIRING_MANAGER("dashhm"),

    EMAIL_TEMPLATE_SYSTEM_ADMIN("etsa"),
    EMAIL_TEMPLATE_ADMIN("eta"),
    EMAIL_TEMPLATE_CREATE("etc"),
    EMAIL_TEMPLATE_EDIT("ete"),
    EMAIL_TEMPLATE_SEARCH("ets"),

    INTERVIEW_PLAN_TEMPLATE_SYSTEM_ADMIN("iptsa"),
    INTERVIEW_PLAN_TEMPLATE_ADMIN("ipta"),
    INTERVIEW_PLAN_TEMPLATE_CREATE("iptc"),
    INTERVIEW_PLAN_TEMPLATE_EDIT("ipte"),
    INTERVIEW_PLAN_TEMPLATE_SEARCH("ipts"),

    RECRUITMENT_PIPELINE_TEMPLATE_SYSTEM_ADMIN("rptsa"),
    RECRUITMENT_PIPELINE_TEMPLATE_ADMIN("rpta"),
    RECRUITMENT_PIPELINE_TEMPLATE_CREATE("rptc"),
    RECRUITMENT_PIPELINE_TEMPLATE_EDIT("rpte"),
    RECRUITMENT_PIPELINE_TEMPLATE_SEARCH("rpts"),

    SCREENING_QUESTION_TEMPLATE_ADMIN("sqta"),
    SCREENING_QUESTION_TEMPLATE_SYSTEM_ADMIN("sqtsa"),

    JOB_POSITION_ADMIN("jpa"),
    ;

    private final String code;

    PermissionType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
