package com.deepconnect.ats.candidate.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.candidate.dto.CandidateApplicationRes;
import com.deepconnect.ats.candidate.dto.CandidateResMin;
import com.deepconnect.ats.candidatepipeline.repo.CandidateEvaluationRoundRepository;
import com.deepconnect.ats.candidatepipeline.service.CandidateInterviewAccess;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobScreeningQuestion;
import com.deepconnect.ats.job.repo.JobScreeningQuestionRepository;
import com.deepconnect.ats.job.service.JobPositionAccessService;
import com.deepconnect.ats.job.service.JobPositionService;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.model.JobApplicationScreeningQuestionAnswer;
import com.deepconnect.ats.jobapplication.repo.JobApplicationAnswerRepository;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class CandidateApplicationService {
    private final JobApplicationRepository jobApplicationRepository;
    private final JobApplicationAnswerRepository jobApplicationAnswerRepository;
    private final JobScreeningQuestionRepository jobScreeningQuestionRepository;
    
    private final JobPositionService jobPositionService;
    private final JobPositionAccessService jobPositionAccessService;
    private final CandidateEvaluationRoundRepository rounds;

    @Value("${ats.storage.root:./uploads}")
    private String storageRoot;

    /**
     * Get all candidates given job Public ID as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @param jobId the public ID of the job position
     * @return a list of minimal candidate representations for the given job position
     */
    @Transactional(readOnly = true)
    public List<CandidateResMin> findAllAsList(String jobId) {
        jobPositionService.assertReadAccess(jobId);
        List<JobApplication> jobApplications = jobApplicationRepository.findByJobPositionPublicId(jobId);
        return jobApplications.stream().map(app -> CandidateResMin.from(app)).toList();
    }

    @Transactional(readOnly = true)
    public CandidateApplicationRes get(String candidateId) {
        Context context = authorizedContext(candidateId);
        List<JobApplicationScreeningQuestionAnswer> records = jobApplicationAnswerRepository.findByJobApplicationId(context.application().getId());
        Map<Long, JobScreeningQuestion> byId = jobScreeningQuestionRepository.findByJobPositionIdOrderByIdAsc(context.job().getId()).stream()
                .collect(Collectors.toMap(JobScreeningQuestion::getId, Function.identity()));
        for (JobApplicationScreeningQuestionAnswer answer : records) {
            if (!byId.containsKey(answer.getJobScreeningQuestionId()) || answer.getAnswer() == null) {
                throw new InternalServerException("Application references an invalid screening question answer");
            }
        }
        List<CandidateApplicationRes.Answer> result = records.stream()
                .sorted(Comparator.comparing((JobApplicationScreeningQuestionAnswer answer) ->
                        byId.get(answer.getJobScreeningQuestionId()).getOrder())
                        .thenComparing(JobApplicationScreeningQuestionAnswer::getId))
                .map(answer -> new CandidateApplicationRes.Answer(
                        byId.get(answer.getJobScreeningQuestionId()).getLabel(), List.copyOf(answer.getAnswer())))
                .toList();
        return CandidateApplicationRes.from(context.application(), context.job().getPublicId(), context.job().getTitle(), result);
    }

    @Transactional(readOnly = true)
    public Resume resume(String candidateId) {
        JobApplication application = authorizedContext(candidateId).application();
        String stored = application.getResumePath();
        String filename = application.getResumeName();
        if (stored == null || !stored.matches("job-applications/[0-9a-fA-F-]{36}\\.(pdf|doc|docx)")
                || filename == null || filename.isBlank() || filename.chars().anyMatch(Character::isISOControl)) {
            throw new InternalServerException("Invalid application resume metadata");
        }
        try {
            Path root = Paths.get(storageRoot).toRealPath();
            Path folder = root.resolve("job-applications").toRealPath();
            Path path = root.resolve(stored).toRealPath();
            if (!folder.startsWith(root) || !path.getParent().equals(folder) || !Files.isRegularFile(path)) {
                throw new InternalServerException("Invalid application resume path");
            }
            return new Resume(path, filename);
        } catch (IOException e) {
            log.error("Failed to access application resume", e);
            throw new InternalServerException("Failed to access application resume");
        }
    }

    private Context authorizedContext(String candidateId) {
        var user = AuthService.getLoggedInUser();
        JobApplication application = jobApplicationRepository.findForCandidateDetail(candidateId, user.getTenantId())
                .orElseThrow(() -> new CustomException(CustomExceptionType.JOB_PIPELINE_STALE));
        JobPosition job = application.getJobPosition();
        CandidateInterviewAccess.assertRead(user, job, application.getId(), rounds, jobPositionAccessService);
        return new Context(job, application);
    }

    public record Resume(Path path, String filename) {}
    private record Context(JobPosition job, JobApplication application) {}
}
