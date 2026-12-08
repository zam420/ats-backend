package com.deepconnect.ats.dashboard.enums;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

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

    public LocalDateTime start(LocalDateTime reference) {
        var date = reference.toLocalDate();
        return switch (this) {
            case ONE_DAY -> date.atStartOfDay();
            case ONE_WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
            case TWO_WEEKS -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1).atStartOfDay();
            case ONE_MONTH -> date.withDayOfMonth(1).atStartOfDay();
        };
    }

    public LocalDateTime endExclusive(LocalDateTime reference) {
        var date = reference.toLocalDate();
        return switch (this) {
            case ONE_DAY -> date.plusDays(1).atStartOfDay();
            case ONE_WEEK, TWO_WEEKS -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1).atStartOfDay();
            case ONE_MONTH -> date.withDayOfMonth(1).plusMonths(1).atStartOfDay();
        };
    }
}
