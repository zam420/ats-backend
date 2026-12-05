package com.deepconnect.ats.candidate.service;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.converter.WordToHtmlConverter;
import org.apache.poi.hwpf.usermodel.PictureType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.candidate.dto.CandidateApplicationRes;
import com.deepconnect.ats.candidate.dto.CandidateJobDescriptionRes;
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

    @Value("${jobApplication.dir}")
    private String jobApplicationsDir;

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
        var user = AuthService.getLoggedInUser();
        if (!user.hasPermission("jpa") && !user.hasPermission("jpc")) {
            return CandidateApplicationRes.from(context.application(), context.job().getPublicId(), context.job().getTitle(), List.of());
        }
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
        if (stored == null || !stored.matches(jobApplicationsDir + "/[0-9a-fA-F-]{36}\\.(pdf|doc|docx)")
                || filename == null || filename.isBlank() || filename.chars().anyMatch(Character::isISOControl)) {
            throw new InternalServerException("Invalid application resume metadata");
        }
        try {
            Path root = Paths.get(storageRoot).toRealPath();
            Path folder = root.resolve(jobApplicationsDir).toRealPath();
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

    @Transactional(readOnly = true)
    public CandidateJobDescriptionRes jobDescription(String candidateId) {
        return jobPositionService.toJobDescription(authorizedContext(candidateId).job());
    }

    @Transactional(readOnly = true)
    public String resumeDocHtml(String candidateId) {
        Resume resume = resume(candidateId);
        if (!resume.path().getFileName().toString().endsWith(".doc")) {
            throw new InternalServerException("Resume is not a DOC file");
        }
        try (var input = Files.newInputStream(resume.path()); var document = new HWPFDocument(input)) {
            var html = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            var converter = new WordToHtmlConverter(html);
            converter.setPicturesManager((bytes, type, name, width, height) -> {
                if (type != PictureType.PNG && type != PictureType.JPEG
                        && type != PictureType.GIF && type != PictureType.BMP) return "";
                return "data:" + type.getMime() + ";base64," + Base64.getEncoder().encodeToString(bytes);
            });
            converter.processDocument(document);
            var transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.METHOD, "html");
            var result = new StringWriter();
            transformer.transform(new DOMSource(html), new StreamResult(result));
            return result.toString();
        } catch (IOException | IllegalArgumentException | ParserConfigurationException | TransformerException e) {
            log.error("Failed to preview application resume", e);
            throw new InternalServerException("Failed to preview application resume");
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
