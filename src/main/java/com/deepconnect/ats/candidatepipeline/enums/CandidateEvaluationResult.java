package com.deepconnect.ats.candidatepipeline.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum CandidateEvaluationResult implements LocalizedBaseEnum {
    STRONG_HIRE(0, "strongHire"),
    STRONG_NO_HIRE(1, "strongNoHire"),
    CANCELLED(2, "cancelled"),
    HIRE(3, "hire"),
    NO_HIRE(4, "noHire");

    @JsonValue
    private final Integer id;
    private final String key;

    CandidateEvaluationResult(Integer id, String key) {
        this.id = id;
        this.key = "enums.candidateEvaluationResult." + key;
    }
}
