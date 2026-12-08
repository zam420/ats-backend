package com.deepconnect.ats.candidate.dto;

import lombok.Data;
import java.time.LocalDateTime;

import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;
import com.deepconnect.ats.jobapplication.model.JobApplication;

@Data
public class CandidateResBase {

    protected String id;
    protected String firstName;
    protected String lastName;
    protected String preferredName;
    protected String email;
    protected String currentLocation;
    protected LocalDateTime createdAt;
    protected CandidateEvaluationSummary evaluation;
    protected AIEvaluationType aiEvaluation;

    protected CandidateResBase(JobApplication application) {
        this.aiEvaluation = application.getAiEvaluation();
        this.id = application.getPublicId();
        this.firstName = application.getFirstName();
        this.lastName = application.getLastName();
        this.preferredName = application.getPreferredName();
        this.email = application.getEmail();
        this.currentLocation = application.getCurrentLocation();
        this.createdAt = application.getCreatedAt();
    }
    
    public static CandidateResBase from(JobApplication application) {
        return new CandidateResBase(application);
    }

}
