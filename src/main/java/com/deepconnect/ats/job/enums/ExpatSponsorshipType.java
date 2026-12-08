package com.deepconnect.ats.job.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum ExpatSponsorshipType implements LocalizedBaseEnum {
    NOT_SUPPORTED(0, "notSupported"),
    SUPPORTED(1, "supported"),
    SUPPORTED_LOCAL_RESIDENTS_ONLY(2, "supportedLocalResidentsOnly"),
    NOT_APPLICABLE_REMOTE_JOB(3, "notApplicableRemoteJob");

    @JsonValue
    private final Integer id;
    private final String key;

    ExpatSponsorshipType(int id, String key) {
        this.id = id;
        this.key = "enums.expatSponsorshipType." + key;
    }
}
