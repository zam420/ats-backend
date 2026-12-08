package com.deepconnect.ats.job.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum CurrencyType implements LocalizedBaseEnum {
    USD(0), CNY(1), JPY(2), EUR(3), GBP(4), INR(5), SGD(6), BRL(7),
    CZK(8), AUD(9), CAD(10), CHF(11), HKD(12), KRW(13), TWD(14),
    NZD(15), SEK(16), NOK(17), DKK(18), PLN(19), MXN(20), ZAR(21),
    AED(22), SAR(23), THB(24), MYR(25), IDR(26), PHP(27), VND(28);

    @JsonValue
    private final Integer id;

    CurrencyType(int id) {
        this.id = id;
    }

    public String getKey() {
        return "enums.currencyType." + name();
    }
}
