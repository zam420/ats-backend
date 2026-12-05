package com.deepconnect.ats.tenant.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseExtendedEnum;
import lombok.Getter;

@Getter
public enum SubscriptionTier implements LocalizedBaseExtendedEnum {
    CORE(0, "core"), PLUS(1, "plus"), PRO(2, "pro");

    private final Integer id;
    private final String key;

    SubscriptionTier(int id, String key) {
        this.id = id;
        this.key = "enums.subscriptionTier." + key;
    }

    @Override
    public String getCode() {
        return name();
    }
}
