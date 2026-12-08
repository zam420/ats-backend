package com.deepconnect.ats.candidate.dto;

import java.util.Map;

import com.deepconnect.ats.candidatepipeline.enums.CandidateEvaluationStatus;
import com.deepconnect.ats.candidatepipeline.model.CandidateEvaluationRound;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.model.JobApplication;

import lombok.Getter;

@Getter
public class CandidateEvaluationDirectoryRes extends CandidatePipelineEvaluationRes {
    private final String jobId;
    private final String phone;
    private final String resumeName;
    private final String jobTitle;
    private final JobStatus jobStatus;
    private final String jobDepartment;
    private final boolean rejected;
    private final boolean closed;
    private final boolean onboarded;

    public CandidateEvaluationDirectoryRes(JobApplication application, JobPosition job, String department,
            String stageName, String stageType, CandidateEvaluationRound round, Map<String, String> interviewerNames,
            CandidateEvaluationStatus status, boolean rejected) {
        super(application, stageName, stageType, round, interviewerNames, status);
        this.jobId = job.getPublicId();
        this.phone = application.getCountryCode() + " " + application.getPhoneNumber();
        this.resumeName = application.getResumeName();
        this.jobTitle = job.getTitle();
        this.jobStatus = job.getStatus();
        this.jobDepartment = department;
        this.rejected = rejected;
        this.closed = application.isClosed();
        this.onboarded = application.isOnboarded();
    }
}
