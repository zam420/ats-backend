package com.deepconnect.ats.rbac.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;

@Getter 
public enum RoleType implements LocalizedBaseExtendedEnum {

    SYSTEM_ADMIN("sa"),
    HR_ADMIN("hra", true, false),
    RECRUITER("rec", true, false),
    HIRING_MANAGER("hm", true, false),
    INTERVIEWER("itv", true, false),
    CANDIDATE("cdt", false, true);

    @JsonIgnore 
    @JsonValue
    private final Integer id;

    private final String key;
    private final String code;

    @JsonIgnore 
    private final String roleCode;

    @JsonIgnore 
    private final Boolean isTenantRole;

    @JsonIgnore 
    private final Boolean isCandidateRole;

    private static final String enumsKeyPrefix = "enums.roleType.";

    RoleType(String key) {
        this(key, false, false);
    }

    RoleType(String key, Boolean isTenantRole, Boolean isCandidateRole) {
        this.roleCode = key;
        this.key = enumsKeyPrefix + key;
        this.id = this.ordinal();
        this.code = this.name();
        this.isTenantRole = isTenantRole;
        this.isCandidateRole = isCandidateRole;
    }

    public static RoleType fromRoleCode(String roleCode) {
        for (RoleType role : RoleType.values()) {
            if (role.getRoleCode().equals(roleCode)) {
                return role;
            }
        }
        throw new IllegalArgumentException("Invalid role code: " + roleCode);
    }

}
