package com.deepconnect.ats.candidatepipeline.dto;

import java.time.LocalDateTime;
import com.deepconnect.ats.job.enums.JobStatus;

public record CandidateDirectoryRes(String id, String jobId, String name, String email, String phone, String currentLocation,
        String resumeName, String jobTitle, JobStatus jobStatus, String jobDepartment, LocalDateTime createdAt, boolean closed,
        String stageName, String stageType, String closedAtStageName,
        String closedAtStageType, String closedReason, Boolean considerForOtherOpenings) {}
