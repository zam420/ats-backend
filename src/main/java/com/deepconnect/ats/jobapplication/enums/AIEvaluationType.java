package com.deepconnect.ats.jobapplication.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum AIEvaluationType implements LocalizedBaseExtendedEnum {
    NONE(0, "none"),
    STRONG_HIRE(1, "strongHire"),
    HIRE(2, "hire"),
    NO_HIRE(3, "noHire"),
    STRONG_NO_HIRE(4, "strongNoHire");

    @JsonValue
    private final Integer id;
    private final String key;
    private final String code;

    AIEvaluationType(Integer id, String key) {
        this.id = id;
        this.key = "enums.aiEvaluationType." + key;
        this.code = name();
    }
}
