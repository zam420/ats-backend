package com.deepconnect.ats.aiscreening;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobScreeningQuestion;
import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.jobapplication.repo.JobApplicationAnswerRepository;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Rates new applications with a local LLM. The rating is only a recommendation shown on the pipeline board;
 * any failure leaves the application unrated (NONE) and never affects the application itself.
 */
@Service
@Slf4j
public class AiScreeningService {
    private final JobApplicationRepository applications;
    private final JobApplicationAnswerRepository answers;
    private final AiScreening.Client aiScreeningClient;
    private final ResumeTextExtractor extractor;
    private final TransactionTemplate transactions;
    private final boolean enabled;
    private final String storageRoot;

    public AiScreeningService(JobApplicationRepository applications, JobApplicationAnswerRepository answers,
            AiScreening.Client aiScreeningClient, ResumeTextExtractor extractor, PlatformTransactionManager transactionManager,
            @Value("${ats.ai-screening.enabled:false}") boolean enabled,
            @Value("${ats.storage.root:./uploads}") String storageRoot) {
        this.applications = applications;
        this.answers = answers;
        this.aiScreeningClient = aiScreeningClient;
        this.extractor = extractor;
        this.transactions = new TransactionTemplate(transactionManager);
        this.enabled = enabled;
        this.storageRoot = storageRoot;
    }

    @Async("aiScreeningExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationSubmitted(AiScreeningRequestedEvent event) {
        if (!enabled) return;
        screen(event.applicationId());
    }

    void screen(Long applicationId) {
        try {
            log.info("AI screening: building input for application {}", applicationId);
            AiScreening.Input input = transactions.execute(status -> buildInput(applicationId));
            log.info("AI screening: calling LLM to evaluate application {}", applicationId);
            AiScreening.Result result = aiScreeningClient.evaluate(input);
            transactions.executeWithoutResult(status -> applications.findById(applicationId).ifPresent(application -> {
                application.setAiEvaluation(result.rating());
                application.setAiEvaluationReason(result.reason());
                applications.save(application);
            }));
            log.info("AI screening completed for application {}", applicationId);
        } catch (Exception e) {
            log.warn("AI screening failed for application {}", applicationId, e);
        }
    }

    private AiScreening.Input buildInput(Long applicationId) {
        JobApplication application = applications.findById(applicationId).orElseThrow();
        if (application.getAiEvaluation() != AIEvaluationType.NONE) throw new IllegalStateException("Already rated");
        JobPosition job = application.getJobPosition();
        Path root = Paths.get(storageRoot).toAbsolutePath().normalize();
        Path resume = root.resolve(application.getResumePath()).normalize();
        if (!resume.startsWith(root)) throw new IllegalStateException("Invalid resume path");
        String resumeText;
        try {
            resumeText = extractor.extract(resume);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read resume", e);
        }
        if (resumeText.isBlank()) throw new IllegalStateException("Resume has no extractable text");
        Map<Long, JobScreeningQuestion> questions = job.getScreeningQuestions() == null ? Map.of()
                : job.getScreeningQuestions().stream().collect(Collectors.toMap(JobScreeningQuestion::getId, Function.identity()));
        List<AiScreening.Answer> qa = answers.findByJobApplicationId(applicationId).stream()
                .filter(answer -> questions.containsKey(answer.getJobScreeningQuestionId()))
                .sorted(Comparator.comparing(answer -> questions.get(answer.getJobScreeningQuestionId()).getOrder()))
                .map(answer -> new AiScreening.Answer(questions.get(answer.getJobScreeningQuestionId()).getLabel(),
                        List.copyOf(answer.getAnswer())))
                .toList();
        return new AiScreening.Input(job.getTitle(), Jsoup.parse(job.getDescription()).text(), resumeText, qa);
    }
}
