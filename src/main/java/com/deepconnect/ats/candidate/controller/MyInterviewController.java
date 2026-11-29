package com.deepconnect.ats.candidate.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.deepconnect.ats.candidate.dto.MyInterviewDto;
import com.deepconnect.ats.candidatepipeline.service.MyInterviewService;
import com.deepconnect.ats.dto.ApiResult;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/my-interviews")
@RequiredArgsConstructor
public class MyInterviewController {
    private final MyInterviewService service;

    @GetMapping
    @PreAuthorize("hasAuthority('itvs')")
    public ApiResult<List<MyInterviewDto>> list() {
        return ApiResult.success(service.list());
    }
}
