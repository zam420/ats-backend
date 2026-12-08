package com.deepconnect.ats.job.dto;

import com.deepconnect.ats.job.model.JobPosition;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class JobAutomatedEmails {
    @Size(min = 1, max = 12)
    private String applicationAcknowledgementTemplate;
    @Size(min = 1, max = 12)
    private String rejectionTemplate;
    @Size(min = 1, max = 12)
    private String futureHireRejectionTemplate;
    @Size(min = 1, max = 12)
    private String onlineEvaluationInviteTemplate;
    @Size(min = 1, max = 12)
    private String onsiteEvaluationInviteTemplate;

    public static JobAutomatedEmails from(JobPosition position) {
        var result = new JobAutomatedEmails();
        result.setApplicationAcknowledgementTemplate(position.getApplicationAcknowledgementTemplate());
        result.setRejectionTemplate(position.getRejectionTemplate());
        result.setFutureHireRejectionTemplate(position.getFutureHireRejectionTemplate());
        result.setOnlineEvaluationInviteTemplate(position.getOnlineEvaluationInviteTemplate());
        result.setOnsiteEvaluationInviteTemplate(position.getOnsiteEvaluationInviteTemplate());
        return result;
    }
}
