package com.deepconnect.ats.department.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import com.deepconnect.ats.department.service.DepartmentService;
import com.deepconnect.ats.tenant.service.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.department.dto.DepartmentReq;
import com.deepconnect.ats.department.dto.DepartmentRes;
import com.deepconnect.ats.department.dto.DepartmentResBase;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/department")
@RequiredArgsConstructor
@Validated // 1. Required at the class level for path variable/request param validation
public class DepartmentController {

    private final DepartmentService departmentService;
    private final TenantService tenantService;

    @PreAuthorize("hasAuthority('dptc')")
    @PostMapping(value = "/create")
    public ApiResult<Map<String, String>> create(@RequestBody @Valid DepartmentReq req) {
        return ApiResult.success(Collections.singletonMap("id", departmentService.create(req)));
    }

    @PreAuthorize("hasAuthority('dpte')")
    @PostMapping(value = "/update")
    public ApiResult<Map<String, String>> update(@RequestBody @Valid DepartmentReq req) {
        return ApiResult.success(Collections.singletonMap("id", departmentService.update(req)));
    }

    @PreAuthorize("hasAuthority('dpte')")
    @PostMapping("/deactivate/{id}")
    public ApiResult<Boolean> deactivate(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}") String id) {
        departmentService.deactivate(id);
        return ApiResult.success(true);
    }

    @PreAuthorize("hasAuthority('dpts')")
    @GetMapping("/all")
    public ApiResult<List<DepartmentRes>> findAll(AtsPageQuery query) {
        return ApiResult.success(departmentService.findAll(query));
    }

    @PreAuthorize("hasAnyAuthority('jps', 'jpc', 'jpe')")
    @GetMapping("/job-options")
    public ApiResult<List<DepartmentRes>> jobOptions(AtsPageQuery query) {
        return ApiResult.success(departmentService.findAll(query));
    }

    @PreAuthorize("hasAuthority('dpts')")
    @GetMapping("/brand")
    public ApiResult<Map<String, String>> brand() {
        return ApiResult.success(Collections.singletonMap("name", tenantService.findCurrent().getName()));
    }

    @PreAuthorize("hasAuthority('dpts')")
    @GetMapping("/{id}")
    public ApiResult<DepartmentRes> findById(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}")String id) {
        return ApiResult.success(departmentService.findByDeactivatedFalseAndPublicId(id));
    }

    /**
     * Get all departments for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @param query
     * @return
     */
    @PreAuthorize("hasAuthority('dpts')")
    @GetMapping("/list")
    public ApiResult<List<DepartmentResBase>> findAllAsList() {
        return ApiResult.success(departmentService.findAllAsList());
    }

}
