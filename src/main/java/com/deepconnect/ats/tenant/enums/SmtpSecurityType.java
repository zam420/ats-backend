package com.deepconnect.ats.tenant.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import lombok.Getter;

@Getter
public enum SmtpSecurityType implements LocalizedBaseExtendedEnum {
    STARTTLS(0, "starttls"), TLS(1, "tls"), NONE(2, "none");

    private final Integer id;
    private final String key;

    SmtpSecurityType(int id, String key) {
        this.id = id;
        this.key = "enums.smtpSecurityType." + key;
    }

    @Override
    public String getCode() {
        return name();
    }
}
