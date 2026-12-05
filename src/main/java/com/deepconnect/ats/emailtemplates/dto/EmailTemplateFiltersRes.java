package com.deepconnect.ats.emailtemplates.dto;

import java.util.List;

import com.deepconnect.ats.user.dto.UserSummaryRes;
import com.deepconnect.ats.common.dto.EnumsExtendedRes;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class EmailTemplateFiltersRes {
    private List<UserSummaryRes> users;
    private String systemDefaultEmail;
    private List<String> smtpAccounts;
    private List<EnumsExtendedRes> emailTemplateTypes;
    private List<EnumsExtendedRes> emailTemplatePlaceholderTypes;
}
