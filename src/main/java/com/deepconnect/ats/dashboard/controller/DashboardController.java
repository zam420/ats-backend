package com.deepconnect.ats.dashboard.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.deepconnect.ats.common.dto.EnumsRes;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.dashboard.dto.DashboardRes;
import com.deepconnect.ats.dashboard.enums.StatisticsPeriod;
import com.deepconnect.ats.dashboard.service.DashboardService;
import com.deepconnect.ats.dto.ApiResult;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('dash')")
public class DashboardController {
    private final DashboardService dashboard;
    private final EnumsResService enums;

    @GetMapping("/periods")
    public ApiResult<List<EnumsRes>> periods() {
        return ApiResult.success(enums.from(StatisticsPeriod.values()));
    }

    @GetMapping("/hra")
    @PreAuthorize("hasAuthority('dashhra')")
    public ApiResult<DashboardRes> hra(@RequestParam(defaultValue = "1") Integer period) {
        return ApiResult.success(dashboard.hra(enums.resolve(period, StatisticsPeriod.values())));
    }

    @GetMapping("/recruiter")
    @PreAuthorize("hasAuthority('dashrec')")
    public ApiResult<DashboardRes> recruiter(@RequestParam(defaultValue = "1") Integer period) {
        return ApiResult.success(dashboard.recruiter(enums.resolve(period, StatisticsPeriod.values())));
    }

    @GetMapping("/hiring-manager")
    @PreAuthorize("hasAuthority('dashhm')")
    public ApiResult<DashboardRes> hiringManager(@RequestParam(defaultValue = "1") Integer period) {
        return ApiResult.success(dashboard.hiringManager(enums.resolve(period, StatisticsPeriod.values())));
    }
}
