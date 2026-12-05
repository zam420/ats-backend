package com.deepconnect.ats.emailtemplates.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import com.deepconnect.ats.emailtemplates.dto.EmailTemplateDetailsRes;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateFiltersRes;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateReq;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateRes;
import com.deepconnect.ats.emailtemplates.service.EmailTemplateService;
import com.deepconnect.ats.user.dto.UserSummaryRes;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.deepconnect.ats.dto.ApiResult;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/emailtemplate")
@RequiredArgsConstructor
@Validated // 1. Required at the class level for path variable/request param validation
public class EmailTemplateController {

    private final EmailTemplateService emailTemplateService;

    @PreAuthorize("hasAuthority('etc')")
    @PostMapping("/create")
    public ApiResult<Map<String, String>> create(@RequestBody @Valid EmailTemplateReq req) {
        return ApiResult.success(Collections.singletonMap("id", emailTemplateService.create(req)));
    }

    @PreAuthorize("hasAuthority('etc')")
    @PostMapping("/saveas")
    public ApiResult<Map<String, String>> saveAs(@RequestBody @Valid EmailTemplateReq req) {
        return ApiResult.success(Collections.singletonMap("id", emailTemplateService.create(req)));
    }

    @PreAuthorize("hasAuthority('ete')")
    @PostMapping("/update")
    public ApiResult<Map<String, String>> update(@RequestBody @Valid EmailTemplateReq req) {
        return ApiResult.success(Collections.singletonMap("id", emailTemplateService.update(req)));
    }

    @PreAuthorize("hasAuthority('ete')")
    @PostMapping("/deactivate/{id}")
    public ApiResult<Boolean> deactivate(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}") String id) {
        emailTemplateService.deactivate(id);
        return ApiResult.success(true);
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/all")
    public ApiResult<AtsPageRsp<EmailTemplateRes>> findAll(AtsPageQuery query) {
        return ApiResult.success(emailTemplateService.findAll(query));
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/{id}")
    public ApiResult<EmailTemplateDetailsRes> findById(
        @PathVariable @NotBlank(message = "{field.common.id}{validation.notBlank}")String id) {
        return ApiResult.success(emailTemplateService.findByPublicIdForTenant(id));
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/owned")
    public ApiResult<AtsPageRsp<EmailTemplateRes>> findAllForPlanOwner(AtsPageQuery query) {
        return ApiResult.success(emailTemplateService.findAllForPlanOwner(query));
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/shared")
    public ApiResult<AtsPageRsp<EmailTemplateRes>> findAllSharedWithUser(AtsPageQuery query) {
        return ApiResult.success(emailTemplateService.findAllSharedWithUser(query));
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/templates")
    public ApiResult<AtsPageRsp<EmailTemplateRes>> findAllSystemTemplates(AtsPageQuery query) {
        return ApiResult.success(emailTemplateService.findAllSystemTemplates(query));
    }

    @PreAuthorize("hasAuthority('ets')")
    @GetMapping("/filters")
    public ApiResult<EmailTemplateFiltersRes> getFilters() throws Exception {
        return ApiResult.success(emailTemplateService.getFilters());
    }

    @PreAuthorize("hasAuthority('etsa')")
    @PostMapping("/templates/create")
    public ApiResult<Map<String, String>> createSystemTemplate(@RequestBody @Valid EmailTemplateReq req) {
        return ApiResult.success(Collections.singletonMap("id", emailTemplateService.createSystemTemplate(req)));
    }

    @PreAuthorize("hasAuthority('etsa')")
    @PostMapping("/templates/update")
    public ApiResult<Map<String, String>> updateSystemTemplate(@RequestBody @Valid EmailTemplateReq req) {
        return ApiResult.success(Collections.singletonMap("id", emailTemplateService.updateSystemTemplate(req)));
    }

    /**
     * Get all interview plans for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @param query
     * @return
     */
    // @PreAuthorize("hasAuthority('ipts')")
    // @GetMapping("/list")
    // public ApiResult<List<EvaluationPlanRes>> findAllAsList() {
    //     return ApiResult.success(emailTemplateService.findAllAsList());
    // }

    // @PreAuthorize("hasAuthority('ipts')")
    // @GetMapping("/listByJob")
    // public ApiResult<List<EvaluationPlanRes>> listProcessTemplateByJob(@RequestParam(required = false) Long jobId) {
    //     throw new UnsupportedOperationException("Listing process templates by job is not implemented yet.");
    //     // return ApiResult.success(emailTemplateService.listProcessTemplates()); //TODO: bug in original code, not returning results by jobId param
    // }

}
