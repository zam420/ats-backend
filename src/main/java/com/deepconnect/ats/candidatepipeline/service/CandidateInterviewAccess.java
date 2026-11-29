package com.deepconnect.ats.candidatepipeline.service;

import java.util.Objects;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.enums.AccessType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.service.JobPositionAccessService;

public final class CandidateInterviewAccess {
    private CandidateInterviewAccess() {}

    public static boolean interviewerOnly(LoggedInUserDetails user) {
        return user.hasPermission("itvs") && !user.hasPermission("jps");
    }

    public static boolean assignmentOnly(LoggedInUserDetails user, JobPosition job, JobPositionAccessService access) {
        return user.hasPermission("itvs") && (!user.hasPermission("jps")
                || access.getAccessType(user, job) == AccessType.NONE);
    }

    public static void assertRead(LoggedInUserDetails user, JobPosition job, Long applicationId,
            CandidateEvaluationRoundRepository rounds, JobPositionAccessService access) {
        if (!assignmentOnly(user, job, access)) {
            access.assertReadAccess(user, job);
            return;
        }
        if (user.getTenantId() == null || !Objects.equals(user.getTenantId(), job.getTenantId())
                || user.getPublicId() == null
                || rounds.findByJobApplicationIdOrderByOrderAsc(applicationId).stream()
                    .noneMatch(round -> round.getInterviewers() != null
                            && round.getInterviewers().contains(user.getPublicId()))) {
            throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
        }
    }
}
