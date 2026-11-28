package com.deepconnect.ats.candidatepipeline.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum CandidateEvaluationDecision implements LocalizedBaseEnum {
    HIRE(0, "hire"),
    NO_HIRE(1, "noHire");

    @JsonValue
    private final Integer id;
    private final String key;

    CandidateEvaluationDecision(Integer id, String key) {
        this.id = id;
        this.key = "enums.candidateEvaluationResult." + key;
    }
}
