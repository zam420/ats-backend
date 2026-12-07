package com.deepconnect.ats.dashboard.enums;

import java.time.LocalDateTime;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.Getter;

@Getter
public enum StatisticsPeriod implements LocalizedBaseEnum {
    ONE_DAY(0, "oneDay"),
    ONE_WEEK(1, "oneWeek"),
    TWO_WEEKS(2, "twoWeeks"),
    ONE_MONTH(3, "oneMonth");

    @JsonValue
    private final Integer id;
    private final String key;

    StatisticsPeriod(Integer id, String key) {
        this.id = id;
        this.key = "enums.statisticsPeriod." + key;
    }

    public LocalDateTime cutoff(LocalDateTime end) {
        return switch (this) {
            case ONE_DAY -> end.minusDays(1);
            case ONE_WEEK -> end.minusWeeks(1);
            case TWO_WEEKS -> end.minusWeeks(2);
            case ONE_MONTH -> end.minusMonths(1);
        };
    }
}
