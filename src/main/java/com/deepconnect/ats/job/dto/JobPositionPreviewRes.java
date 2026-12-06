package com.deepconnect.ats.job.dto;

import com.deepconnect.ats.job.model.JobPosition;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JobPositionPreviewRes extends JobPositionDetailsRes {

    private String brandName;
    private String jobPostingLogoPath;
    private String companyLogoUrl;

    private JobPositionPreviewRes(JobPosition entity) {
        super(entity);
    }

    public static JobPositionPreviewRes from(JobPosition entity, String companyLogoUrl) {
        JobPositionPreviewRes res = new JobPositionPreviewRes(entity);
        JobPositionDetailsRes.copyDetails(entity, res);
        res.setBrandName(entity.getTenant().getName());
        res.setJobPostingLogoPath(entity.getTenant().getJobPostingLogoPath());
        res.setCompanyLogoUrl(companyLogoUrl);
        return res;
    }
}
