package com.deepconnect.ats.job.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.common.service.EnumsResService;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.job.dto.JobFiltersRes;
import com.deepconnect.ats.job.dto.JobAutomatedEmails;
import com.deepconnect.ats.emailtemplates.dto.EmailTemplateRes;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.emailtemplates.service.EmailTemplateService;
import com.deepconnect.ats.job.dto.JobDepartmentOptionRes;
import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.dto.JobPositionRes;
import com.deepconnect.ats.job.dto.JobPositionSummaryResForCandidate;
import com.deepconnect.ats.job.model.JobEvaluationPlanRound;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.job.model.JobRecruitmentPipelineRound;
import com.deepconnect.ats.job.model.JobScreeningQuestion;
import com.deepconnect.ats.job.security.JobRichTextSanitizer;
import com.deepconnect.ats.job.repo.JobPositionRepository;
import com.deepconnect.ats.job.repo.JobPositionSearchSpecification;
import com.deepconnect.ats.job.repo.JobListingSpecification;
import com.deepconnect.ats.job.repo.JobEvaluationPlanRoundRepository;
import com.deepconnect.ats.evaluationplan.enums.EvaluationPlanRoundType;
import com.deepconnect.ats.evaluationplan.dto.EvaluationPlanRoundReqRes;
import com.deepconnect.ats.evaluationplan.service.EvaluationPlanRoundHelper;
import com.deepconnect.ats.evaluationplan.service.EvaluationPlanService;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineService;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineRoundHelper;
import com.deepconnect.ats.recruitmentpipeline.enums.RecruitmentPipelineRoundType;
import com.deepconnect.ats.jobapplication.repo.JobApplicationRepository;
import com.deepconnect.ats.jobapplication.service.JobApplicationService;
import com.deepconnect.ats.user.service.UserServiceV2;
import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.job.dto.JobPositionReq;
import com.deepconnect.ats.job.repo.JobRecruitmentPipelineRoundRepository;
import com.deepconnect.ats.job.repo.JobScreeningQuestionRepository;
import com.deepconnect.ats.job.dto.JobPositionDetailsRes;
import com.deepconnect.ats.job.dto.JobPositionPreviewRes;
import com.deepconnect.ats.job.dto.JobPositionCandidateRes;
import com.deepconnect.ats.candidate.dto.CandidateJobDescriptionRes;
import com.deepconnect.ats.screeningquestionsform.enums.ScreeningQuestionType;
import com.deepconnect.ats.screeningquestionsform.service.ScreeningQuestionHelper;
import com.deepconnect.ats.common.utils.HashMapUtils;
import com.deepconnect.ats.common.utils.StringUtils;
import com.deepconnect.ats.common.utils.Validation;
import com.deepconnect.ats.common.enums.ValidationFieldType;
import com.deepconnect.ats.screeningquestionsform.service.ScreeningQuestionsFormService;
import com.deepconnect.ats.job.dto.JobFiltersResForCandidate;
import com.deepconnect.ats.tenant.service.TenantLogoStorage;
import com.deepconnect.ats.department.repo.DepartmentRepository;
import com.deepconnect.ats.job.enums.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.ArrayList;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobPositionService {

    @Value("${plans.maxRounds}")
    private int maxRounds;

    @Value("${screeningQuestionsForms.maxControls}")
    private int maxQuestions;

    @Value("${screeningQuestionsForms.rtLabelMaxLength}")
    private Integer rtLabelMaxLength;

    @Value("${screeningQuestionsForms.nonRTLabelMaxLength}")
    private Integer nonRTLabelMaxLength;

    @Value("${jobPosition.shortDescriptionMaxWords}")
    private int shortDescriptionMaxWords;

    @Value("${ats.logo.public-base-url:}")
    private String publicLogoBaseUrl = "";

    private final EvaluationPlanService evaluationPlanService;
    private final RecruitmentPipelineService recruitmentPipelineService;
    private final JobPositionAccessService jobPositionAccessService;
    private final ScreeningQuestionsFormService screeningQuestionsFormService;
    private final JobApplicationService jobApplicationService;
    private final UserServiceV2 userService;
    private final EnumsResService enumsResService;
    private final EmailTemplateService emailTemplateService;

    private final JobPositionRepository jobPositionRepository;
    private final JobEvaluationPlanRoundRepository jobEvaluationPlanRoundRepository;
    private final JobRecruitmentPipelineRoundRepository jobRecruitmentPipelineRoundRepository;
    private final JobScreeningQuestionRepository jobScreeningQuestionRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final DepartmentRepository departmentRepository;

    private String save(JobPosition position, JobPositionReq req, boolean evaluationPlanRoundsChanged, boolean recruitmentPipelineRoundsChanged, boolean screeningQuestionsChanged, List<JobEvaluationPlanRound> evaluationPlanRounds){
        Validation.validateLength(ValidationFieldType.JOB_REQUISITION_ID, 4, 20, req.getRequisitionId().trim().length());
        
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        position.setModifiedByUserId(loggedInUser.getUserId());
        position.setModifiedByUserPublicId(loggedInUser.getPublicId());
        
        position.setTitle(req.getTitle().trim());
        position.setDescription(JobRichTextSanitizer.sanitize(req.getDescription()).trim());
        position.setShortDescription(JobRichTextSanitizer.shortDescription(position.getDescription(), shortDescriptionMaxWords));
        position.setWorkLocation(req.getWorkLocation());
        position.setRequisitionId(req.getRequisitionId().trim());
        position.setNumOfOpenings(req.getNumOfOpenings());
        var department = departmentRepository.findByDeactivatedFalseAndPublicId(req.getDepartment())
            .filter(candidate -> Objects.equals(candidate.getTenantId(), loggedInUser.getTenantId()))
            .orElseThrow(() -> new InternalServerException("Invalid job department"));
        position.setDepartmentId(department.getId());
        position.setDepartmentPublicId(department.getPublicId());
        position.setRecruiters(req.getRecruiters());
        position.setHiringManagers(req.getHiringManagers());
        position.setEmploymentType(enumsResService.resolve(req.getEmploymentType(), JobEmploymentType.values()));
        position.setWorkArrangementType(enumsResService.resolve(req.getWorkArrangementType(), JobWorkArrangementType.values()));
        position.setExpatSponsorship(req.getExpatSponsorship() == null ? ExpatSponsorshipType.NOT_SUPPORTED
            : enumsResService.resolve(req.getExpatSponsorship(), ExpatSponsorshipType.values()));
        position.setMinSalary(req.getMinSalary());
        position.setMaxSalary(req.getMaxSalary());
        position.setSalaryCurrency(enumsResService.resolve(req.getSalaryCurrency(), CurrencyType.values()));
        position.setExperienceLevelType(enumsResService.resolve(req.getExperienceLevelType(), JobExperienceLevelType.values()));
        position.setJobFunction(enumsResService.resolve(req.getJobFunction(), JobFunction.values()));
        position.setApplicationQuestionsDisplayMode(enumsResService.resolve(req.getApplicationQuestionsDisplayMode(), JobQuestionsDisplayMode.values()));
        if (req.getAutomatedEmails() != null) {
            updateAutomatedEmails(position, req.getAutomatedEmails());
        }

        position = jobPositionRepository.save(position);
        if (evaluationPlanRoundsChanged){
            Validation.validateMustAdd(ValidationFieldType.EVALUATION_PLAN_ROUND, req.getEvaluationPlanRounds());
            if (req.getEvaluationPlanRounds().size() > maxRounds) {
                throw new InternalServerException(String.format("Too many rounds. User: %s. Plan: %s. Rounds: %d", loggedInUser.getPublicId(), position.getPublicId(), req.getEvaluationPlanRounds().size()));
            }
            List<JobEvaluationPlanRound> addedRounds = evaluationPlanRounds == null
                    ? evaluationPlanRoundsFromRequest(req, position.getId())
                    : evaluationPlanRounds;
            int planVersion = Math.addExact(jobEvaluationPlanRoundRepository.findLatestPlanVersion(position.getId()), 1);
            for (JobEvaluationPlanRound roundTemplate : addedRounds) {
                roundTemplate.setPlanVersion(planVersion);
                if(!StringUtils.hasText(roundTemplate.getName())) {
                    roundTemplate.setName(enumsResService.from(roundTemplate.getRoundType()).getName());
                }
                else{
                    roundTemplate.setName(roundTemplate.getName().trim());
                }
                if(StringUtils.hasText(roundTemplate.getDescription())) {
                    roundTemplate.setDescription(roundTemplate.getDescription().trim());
                }
            }
            jobEvaluationPlanRoundRepository.saveAll(addedRounds);
        }

        if (recruitmentPipelineRoundsChanged) {
            Validation.validateMustAdd(ValidationFieldType.RECRUITMENT_PIPELINE_STAGE, req.getRecruitmentPipelineRounds());
            if (req.getRecruitmentPipelineRounds().size() > maxRounds) {
                throw new InternalServerException(String.format("Too many rounds. User: %s. Position: %s. Rounds: %d", loggedInUser.getPublicId(), position.getPublicId(), req.getRecruitmentPipelineRounds().size()));
            }
            List<JobRecruitmentPipelineRound> addedRounds = JobRecruitmentPipelineRound.from(req.getRecruitmentPipelineRounds(), position.getId());
            RecruitmentPipelineRoundHelper.validate(addedRounds, loggedInUser.getPublicId(), position.getPublicId());
            for (JobRecruitmentPipelineRound round : addedRounds) {
                if(!StringUtils.hasText(round.getName())) {
                    round.setName(enumsResService.from(round.getRoundType()).getName());
                }
                else{
                    round.setName(round.getName().trim());
                }
                if(StringUtils.hasText(round.getDescription())) {
                    round.setDescription(round.getDescription().trim());
                }
            }
            jobRecruitmentPipelineRoundRepository.saveAll(addedRounds);
        }

        if (screeningQuestionsChanged && !CollectionUtils.isEmpty(req.getScreeningQuestions())) {
            if (req.getScreeningQuestions().size() > maxQuestions) {
                throw new InternalServerException(String.format("Too many questions. User: %s. Position: %s. Questions: %d", loggedInUser.getPublicId(), position.getPublicId(), req.getScreeningQuestions().size()));
            }
            List<JobScreeningQuestion> addedScreeningQuestions = JobScreeningQuestion.from(req.getScreeningQuestions(), position.getId());
            ScreeningQuestionHelper.sanitizeLabels(addedScreeningQuestions);
            int questionSetVersion = Math.addExact(jobScreeningQuestionRepository.findLatestQuestionSetVersion(position.getId()), 1);
            for (JobScreeningQuestion question : addedScreeningQuestions) {
                question.setQuestionSetVersion(questionSetVersion);
                ScreeningQuestionHelper.assertMaxLength(question, rtLabelMaxLength, nonRTLabelMaxLength);
                question.setLabel(question.getLabel().trim());
                question.setDescription(question.getDescription().trim());
                if(!CollectionUtils.isEmpty(question.getOptions())) {
                    for(int i = 0; i < question.getOptions().size(); i++) {
                        question.getOptions().set(i, question.getOptions().get(i).trim());
                    }
                }
            }
            jobScreeningQuestionRepository.saveAll(addedScreeningQuestions);
        }

        return position.getPublicId();
    }

    private void updateAutomatedEmails(JobPosition position, JobAutomatedEmails settings) {
        JobAutomatedEmails previous = JobAutomatedEmails.from(position);
        boolean needsValidation = changedSelection(settings.getApplicationAcknowledgementTemplate(), previous.getApplicationAcknowledgementTemplate())
            || changedSelection(settings.getRejectionTemplate(), previous.getRejectionTemplate())
            || changedSelection(settings.getFutureHireRejectionTemplate(), previous.getFutureHireRejectionTemplate())
            || changedSelection(settings.getOnlineEvaluationInviteTemplate(), previous.getOnlineEvaluationInviteTemplate())
            || changedSelection(settings.getOnsiteEvaluationInviteTemplate(), previous.getOnsiteEvaluationInviteTemplate());
        List<EmailTemplateRes> accessible = needsValidation ? emailTemplateService.findAllAsList() : List.of();
        validateEmailSelection(settings.getApplicationAcknowledgementTemplate(), previous.getApplicationAcknowledgementTemplate(), EmailTemplateType.APPLICATION_ACKNOWLEDGEMTN, accessible);
        validateEmailSelection(settings.getRejectionTemplate(), previous.getRejectionTemplate(), EmailTemplateType.REJECTION, accessible);
        validateEmailSelection(settings.getFutureHireRejectionTemplate(), previous.getFutureHireRejectionTemplate(), EmailTemplateType.REJECTION, accessible);
        validateEmailSelection(settings.getOnlineEvaluationInviteTemplate(), previous.getOnlineEvaluationInviteTemplate(), EmailTemplateType.ONLINE_EVALUATION_INVITE, accessible);
        validateEmailSelection(settings.getOnsiteEvaluationInviteTemplate(), previous.getOnsiteEvaluationInviteTemplate(), EmailTemplateType.ONSITE_EVALUATION_INVITE, accessible);
        position.setApplicationAcknowledgementTemplate(settings.getApplicationAcknowledgementTemplate());
        position.setRejectionTemplate(settings.getRejectionTemplate());
        position.setFutureHireRejectionTemplate(settings.getFutureHireRejectionTemplate());
        position.setOnlineEvaluationInviteTemplate(settings.getOnlineEvaluationInviteTemplate());
        position.setOnsiteEvaluationInviteTemplate(settings.getOnsiteEvaluationInviteTemplate());
    }

    private boolean changedSelection(String selected, String previous) {
        return selected != null && !Objects.equals(selected, previous);
    }

    private void validateEmailSelection(String selected, String previous, EmailTemplateType type, List<EmailTemplateRes> accessible) {
        if (selected == null) return;
        if (!StringUtils.hasText(selected) || selected.length() > 12 ||
                (changedSelection(selected, previous) && accessible.stream().noneMatch(template ->
                    selected.equals(template.getId()) && template.getEmailTemplateType() == type))) {
            throw new InternalServerException("Invalid or inaccessible automated email template");
        }
    }

    @Transactional
    public String create(JobPositionReq req) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        //TODO: think about uniqueness criteria and implement //this.assertUniqueWithinTenantForCreation(loggedInUser.getTenantId(), req.getName());
        JobPosition jobPosition = new JobPosition();
        jobPosition.setCreatedByUserId(loggedInUser.getUserId());
        jobPosition.setCreatedByUserPublicId(loggedInUser.getPublicId());
        jobPosition.setTenantId(loggedInUser.getTenantId());
        //TODO: think about allowing other users as job owner just like evaluation plan
        // if(req.getOwnerId() == null || req.getOwnerId().equals(loggedInUser.getPublicId())) {
        jobPosition.setOwnerId(loggedInUser.getUserId());
        jobPosition.setOwnerPublicId(loggedInUser.getPublicId());
        jobPosition.setOwnerName(loggedInUser.getUsername());
        // }
        // else {
        //     setAnotherUserAsOwner(plan, evaluationPlanAccessService.getAccessType(loggedInUser, plan), req.getOwnerId());
        // }

        jobPosition.setStatus(JobStatus.DRAFT);
        return this.save(jobPosition, req, true, true, true, null);
    }

    @Transactional
    public String update(JobPositionReq req) {
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid Job Position Id: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        JobPosition position = jobPositionRepository.findForUpdate(req.getId(), loggedInUser.getTenantId())
                .orElseThrow(() -> new InternalServerException(String.format("Job Position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        //TODO: think about uniqueness criteria and implement //
        //this.assertUniqueWithinTenantForUpdate(loggedInUser.getTenantId(), req.getName(), plan.getId());
        jobPositionAccessService.assertWriteAccess(loggedInUser, position);
        // if(!loggedInUser.getPublicId().equals(req.getOwnerId())){//if the requested owner is not the logged in user, additional checks are needed
        //     setAnotherUserAsOwner(plan, evaluationPlanAccessService.getAccessType(loggedInUser, plan), req.getOwnerId());
        // }

        List<JobEvaluationPlanRound> addedRounds = evaluationPlanRoundsFromRequest(req, position.getId());
        boolean evaluationPlanRoundsChanged = !EvaluationPlanRoundHelper.roundsEqual(position.getEvaluationPlanRounds(), addedRounds)
            || !sameEvaluationIdentities(position.getEvaluationPlanRounds(), req.getEvaluationPlanRounds());
        if (evaluationPlanRoundsChanged) {
           assertValidEvaluationRoundIds(position.getEvaluationPlanRounds(), req.getEvaluationPlanRounds());
           jobEvaluationPlanRoundRepository.archiveByJobPositionId(position.getId());
        }

        List<JobRecruitmentPipelineRound> addedPipelineRounds = JobRecruitmentPipelineRound.from(req.getRecruitmentPipelineRounds(), position.getId());
        boolean recruitmentPipelineRoundsChanged = !RecruitmentPipelineRoundHelper.roundsEqual(position.getRecruitmentPipelineRounds(), addedPipelineRounds)
            || !sameStageIdentities(position.getRecruitmentPipelineRounds(), addedPipelineRounds);
        if (recruitmentPipelineRoundsChanged) {
            updateRecruitmentPipelineRounds(position, addedPipelineRounds, loggedInUser);
        }

        List<JobScreeningQuestion> addedScreeningQuestions = JobScreeningQuestion.from(req.getScreeningQuestions(), position.getId());
        boolean screeningQuestionsChanged = !ScreeningQuestionHelper.questionsEqual(position.getScreeningQuestions(), addedScreeningQuestions);
        if (screeningQuestionsChanged) {
           jobScreeningQuestionRepository.archiveByJobPositionId(position.getId());
        }

        return this.save(position, req, evaluationPlanRoundsChanged, false, screeningQuestionsChanged, addedRounds);
    }

    private List<JobEvaluationPlanRound> evaluationPlanRoundsFromRequest(JobPositionReq req, Long jobId) {
        List<JobEvaluationPlanRound> rounds = JobEvaluationPlanRound.from(req.getEvaluationPlanRounds(), jobId, true);
        for (JobEvaluationPlanRound round : rounds) {
            round.setPublicId(null);
        }
        return rounds;
    }

    private boolean sameEvaluationIdentities(List<JobEvaluationPlanRound> existing, List<EvaluationPlanRoundReqRes> incoming) {
        if (existing == null || incoming == null || incoming.stream().noneMatch(round -> round.getId() != null)) return true;
        if (existing.size() != incoming.size()) return false;
        for (int i = 0; i < existing.size(); i++) {
            if (!java.util.Objects.equals(existing.get(i).getPublicId(), incoming.get(i).getId())) return false;
        }
        return true;
    }

    private void assertValidEvaluationRoundIds(List<JobEvaluationPlanRound> existing, List<EvaluationPlanRoundReqRes> incoming) {
        Set<String> existingIds = new HashSet<>();
        if (existing != null) {
            existing.forEach(round -> existingIds.add(round.getPublicId()));
        }
        Set<String> used = new HashSet<>();
        if (incoming == null) return;
        for (EvaluationPlanRoundReqRes round : incoming) {
            String id = round.getId();
            if (id != null && (!existingIds.contains(id) || !used.add(id))) {
                throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
            }
        }
    }

    /*Checks whether the identities of recruitment pipeline stages (rounds) remain unchanged between an existing list and an incoming list, matching stages by their order.*/
    private boolean sameStageIdentities(List<JobRecruitmentPipelineRound> existing, List<JobRecruitmentPipelineRound> incoming) {
        if (existing == null || incoming == null || incoming.stream().noneMatch(stage -> stage.getPublicId() != null)) return true;
        if (existing.size() != incoming.size()) return false;
        Map<Integer, String> idsByOrder = new HashMap<>();
        existing.forEach(stage -> idsByOrder.put(stage.getOrder(), stage.getPublicId()));
        return incoming.stream().allMatch(stage -> stage.getPublicId() != null
                && stage.getPublicId().equals(idsByOrder.get(stage.getOrder())));
    }

    /**
     * Updates the recruitment pipeline rounds for a given job position.
     * Validates the incoming pipeline stages, ensures mandatory rounds are present, and checks for consistency with existing stages.
     * If new stages are added, it adds them to the existing recruitment pipeline.
     * If existing stages are updated, it applies those changes.
     * If stages are removed, it removes them only if they are not referenced by active job applications. If they are referenced by closed
     * job applications, it removes the reference to those stages in closed applications without affecting the closed stage information in them.
     * @param position The job position to update.
     * @param incoming The incoming list of recruitment pipeline rounds.
     * @param user The details of the logged-in user performing the update.
     */
    private void updateRecruitmentPipelineRounds(JobPosition position, List<JobRecruitmentPipelineRound> incoming, LoggedInUserDetails user) {
        Validation.validateMustAdd(ValidationFieldType.RECRUITMENT_PIPELINE_STAGE, incoming);
        if (incoming.size() > maxRounds) {
            throw new InternalServerException("Too many recruitment pipeline stages");
        }
        RecruitmentPipelineRoundHelper.validate(incoming, user.getPublicId(), position.getPublicId());
        List<JobRecruitmentPipelineRound> existingRounds = jobRecruitmentPipelineRoundRepository.findByJobPositionIdOrderByOrderAsc(position.getId());
        Map<String, JobRecruitmentPipelineRound> existingRoundsByPublicId = HashMapUtils.getMapFromList(existingRounds, "publicId", String.class, JobRecruitmentPipelineRound.class);
        
        // Track existing stage IDs referenced by the incoming pipeline. This also allows us to identify stages that have been removed.
        Set<String> uniqueIncomingRoundIds = new HashSet<>();
        for (JobRecruitmentPipelineRound incomingRound : incoming) {
            if (incomingRound.getPublicId() == null) continue;
            JobRecruitmentPipelineRound existingRound = existingRoundsByPublicId.get(incomingRound.getPublicId());// Resolve the incoming public ID against the currently persisted stages.
            // Reject the update if:
            // - The supplied ID does not belong to this job position (stale or invalid ID).
            // - The same existing incomingRound ID appears more than once in the incoming payload.
            if (existingRound == null || !uniqueIncomingRoundIds.add(incomingRound.getPublicId())) {
                throw new CustomException(CustomExceptionType.JOB_PIPELINE_STALE);
            }
            if (existingRound.getRoundType() != incomingRound.getRoundType()
                    && (existingRound.getRoundType() == RecruitmentPipelineRoundType.EVALUATING
                        || incomingRound.getRoundType() == RecruitmentPipelineRoundType.EVALUATING)
                    && jobApplicationService.existsByRecruitmentPipelineStageAndClosedFalse(existingRound.getId())) {
                throw new CustomException(CustomExceptionType.JOB_PIPELINE_OCCUPIED_STAGE);
            }
        }

        // If an existing stage is being removed in the incoming payload,
        // Check whether such stages are still referenced by active job applications.
        // Such stages cannot be removed because active applications depend on them.
        for (JobRecruitmentPipelineRound existingRound : existingRounds) {
            if (!uniqueIncomingRoundIds.contains(existingRound.getPublicId()) && jobApplicationService.existsByRecruitmentPipelineStageAndClosedFalse(existingRound.getId())) {
                throw new CustomException(CustomExceptionType.JOB_PIPELINE_OCCUPIED_STAGE);
            }
        }
        // Closed applications retain stage snapshots when their stage is deleted.
        for (int i = 0; i < existingRounds.size(); i++) existingRounds.get(i).setOrder(-i - 1);
        jobRecruitmentPipelineRoundRepository.saveAllAndFlush(existingRounds);
        List<JobRecruitmentPipelineRound> removed = existingRounds.stream().filter(existingRound -> !uniqueIncomingRoundIds.contains(existingRound.getPublicId())).toList();
        if (!removed.isEmpty()) {
            jobApplicationService.clearClosedStages(removed.stream().map(JobRecruitmentPipelineRound::getId).toList());
        }
        position.getRecruitmentPipelineRounds().removeAll(removed);
        jobRecruitmentPipelineRoundRepository.flush();
        List<JobRecruitmentPipelineRound> updated = new ArrayList<>();
        for (JobRecruitmentPipelineRound stage : incoming) {
            JobRecruitmentPipelineRound target = stage.getPublicId() == null ? new JobRecruitmentPipelineRound() : existingRoundsByPublicId.get(stage.getPublicId());
            target.setJobPosition(position);
            target.setJobPositionId(position.getId());
            target.setRoundType(stage.getRoundType());
            target.setName(StringUtils.hasText(stage.getName()) ? stage.getName() : enumsResService.from(stage.getRoundType()).getName());
            target.setDescription(stage.getDescription());
            target.setOrder(stage.getOrder());
            updated.add(target);
            if (stage.getPublicId() == null) position.getRecruitmentPipelineRounds().add(target);
        }
        jobRecruitmentPipelineRoundRepository.saveAll(updated);
    }

    @Transactional
    public void publish(String publicId) {
        JobPosition jobPosition = jobPositionRepository.findForUpdate(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        if (jobPosition.getStatus() != JobStatus.DRAFT) {
            throw new CustomException(CustomExceptionType.JOB_INVALID_STATUS_TRANSITION);
        }
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        jobPosition.setStatus(JobStatus.OPEN);
        jobPosition.setPublishedByUserId(loggedInUser.getUserId());
        jobPosition.setPublishedByUserPublicId(loggedInUser.getPublicId());
        jobPosition.setPublishedAt(LocalDateTime.now());
        this.saveForStatusUpdate(jobPosition);
    }

    @Transactional
    public void close(String publicId) {
        JobPosition jobPosition = jobPositionRepository.findForUpdate(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        if (jobPosition.getStatus() != JobStatus.OPEN) {
            throw new CustomException(CustomExceptionType.JOB_INVALID_STATUS_TRANSITION);
        }
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        jobPosition.setStatus(JobStatus.CLOSED);
        jobPosition.setClosedByUserId(loggedInUser.getUserId());
        jobPosition.setClosedByUserPublicId(loggedInUser.getPublicId());
        jobPosition.setClosedAt(LocalDateTime.now());
        this.saveForStatusUpdate(jobPosition);
    }

    @Transactional
    public void deactivate(String publicId) {
        JobPosition jobPosition = jobPositionRepository.findForUpdate(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        jobPosition.setDeactivated(true);
        this.saveForStatusUpdate(jobPosition);
    }

    private void saveForStatusUpdate(JobPosition jobPosition) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        jobPositionAccessService.assertWriteAccess(loggedInUser, jobPosition);
        jobPosition.setModifiedByUserId(loggedInUser.getUserId());
        jobPosition.setModifiedByUserPublicId(loggedInUser.getPublicId());
        jobPositionRepository.save(jobPosition);
    }

    @Transactional(readOnly = true)
    public JobPositionDetailsRes findByPublicIdForTenant(String publicId) {
        JobPosition position = jobPositionRepository.findByPublicIdAndTenantIdAndDeactivatedFalse(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        jobPositionAccessService.assertReadAccess(AuthService.getLoggedInUser(), position);
        return JobPositionDetailsRes.from(position);
    }

    @Transactional(readOnly = true)
    public JobPositionPreviewRes findPreviewByPublicIdForTenant(String publicId) {
        JobPosition position = jobPositionRepository.findByPublicIdAndTenantIdAndDeactivatedFalse(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        jobPositionAccessService.assertReadAccess(AuthService.getLoggedInUser(), position);
        return JobPositionPreviewRes.from(position,
            TenantLogoStorage.publicUrl(position.getTenant().getJobPostingLogoPath(), publicLogoBaseUrl));
    }

    public void assertReadAccess(String publicId) {
        JobPosition position = jobPositionRepository.findByPublicIdAndTenantIdAndDeactivatedFalse(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        jobPositionAccessService.assertReadAccess(AuthService.getLoggedInUser(), position);
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<JobPositionRes> findAll(JobPositionSearchQuery query) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        boolean isAdmin = jobPositionAccessService.isUserInJobPositionAdminRole(loggedInUser);
        int pageNumber = query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() - 1 : 0;
        int pageSize = query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 10;
        Page<JobPosition> page = jobPositionRepository.findAll(
            JobPositionSearchSpecification.forTenantUser(query, loggedInUser.getTenantId(),
                loggedInUser.getUserId(), loggedInUser.getPublicId(), isAdmin)
                .and(JobListingSpecification.create(query,
                    option -> enumsResService.from(option).getName())),
            PageRequest.of(pageNumber, pageSize));
        Map<Long, Long> counts = new HashMap<>();
        if (!page.isEmpty()) {
            jobApplicationRepository.countForPositions(page.getContent().stream().map(JobPosition::getId).toList())
                .forEach(count -> counts.put(count.getJobPositionId(), count.getApplicationCount()));
        }
        
        HashSet<Long> ownerIds = new HashSet<>();
        for(JobPosition position : page.getContent()) {
            ownerIds.add(position.getOwnerId());
        }
        HashMap<Long, String> ownerIdToUser = userService.findNameByUserIds(ownerIds);
        return AtsPageRsp.of(page.map(position -> {
            JobPositionRes res = JobPositionRes.from(position);
            res.setApplicationCount(counts.getOrDefault(position.getId(), 0L));
            res.setOwnerName(ownerIdToUser.getOrDefault(position.getOwnerId(), ""));
            return res;
        }));
    }

    /**
     * Get all interview plans for the current tenant as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @return
     */
    // @Transactional(readOnly = true)
    // public List<JobPositionRes> findAllAsList() {
    //     LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
    //     boolean isAdmin = jobPositionAccessService.isUserInJobPositionAdminRole(loggedInUser);
    //     List<JobPosition> positions = isAdmin 
    //         ? jobPositionRepository.findAllForTenantAdminAsList(AuthService.getLoggedInTenantId()) 
    //         : jobPositionRepository.findAllForTenantNonAdminAsList(AuthService.getLoggedInTenantId(), loggedInUser.getUserId(), loggedInUser.getPublicId());
    //     return positions.stream().map(JobPositionRes::from).toList();
    // }

    // public AtsPageRsp<JobPosition> listJobPosition(AtsPageQuery query) {
    //     Page<JobPosition> page = jobPositionRepository.findAll(query.toPageable());
    //     return AtsPageRsp.of(page);
    // }

    public Optional<JobPosition> findById(Long id) {
        return jobPositionRepository.findById(id);
    }

    public JobFiltersRes getFilters() {
        return JobFiltersRes.from(
            enumsResService.from(JobEmploymentType.values()),
            enumsResService.from(JobWorkArrangementType.values()),
            enumsResService.from(JobExperienceLevelType.values()),
            enumsResService.from(JobFunction.values()),
            enumsResService.from(CurrencyType.values()),
            enumsResService.from(ExpatSponsorshipType.values()),
            departmentRepository.findAllForTenantAdmin(AuthService.getLoggedInTenantId()).stream()
                .map(JobDepartmentOptionRes::from).toList(),
            enumsResService.from(JobStatus.values()),
            enumsResService.from(JobQuestionsDisplayMode.values()),
            enumsResService.from(JobPostedDateType.values()),
            evaluationPlanService.findAllAsList(),
            recruitmentPipelineService.findAllAsList(),
            screeningQuestionsFormService.findAllAsList(),
            emailTemplateService.findAllAsList(),
            userService.findActiveByRolesForTenant(Set.of(RoleType.RECRUITER, RoleType.HR_ADMIN)),
            userService.findActiveByRolesForTenant(Set.of(RoleType.HIRING_MANAGER, RoleType.HR_ADMIN, RoleType.RECRUITER)),
            userService.findActiveUsersForTenant(),
            enumsResService.from(EvaluationPlanRoundType.values()),
            enumsResService.from(RecruitmentPipelineRoundType.values()),
            enumsResService.from(ScreeningQuestionType.values())
        );
    }

    public JobFiltersResForCandidate getFiltersForCandidates() {
        return JobFiltersResForCandidate.from(
            enumsResService.from(JobEmploymentType.values()),
            enumsResService.from(JobWorkArrangementType.values()),
            enumsResService.from(JobExperienceLevelType.values()),
            enumsResService.from(JobFunction.values()),
            enumsResService.from(ExpatSponsorshipType.values()),
            enumsResService.from(JobPostedDateType.values()),
            enumsResService.from(ScreeningQuestionType.values())
        );
    }

    @Transactional(readOnly = true)
    public AtsPageRsp<JobPositionSummaryResForCandidate> findAllForCandidate(JobPositionSearchQuery query) {
        Page<JobPosition> page = jobPositionRepository.findAll(
            JobPositionSearchSpecification.forCandidate(query), query.toPageable());
        Map<Long, LocalDateTime> appliedDates = candidateApplicationDates(
            page.getContent().stream().map(JobPosition::getId).toList());
        return AtsPageRsp.of(page.map(position -> {
            JobPositionSummaryResForCandidate result = JobPositionSummaryResForCandidate.from(position);
            result.setCompanyLogoUrl(TenantLogoStorage.publicUrl(position.getTenant().getJobPostingLogoPath(), publicLogoBaseUrl));
            result.setAppliedAt(appliedDates.get(position.getId()));
            return result;
        }));
    }

    public CandidateJobDescriptionRes toJobDescription(JobPosition position) {
        return new CandidateJobDescriptionRes(position.getTitle(),
            JobRichTextSanitizer.sanitize(position.getDescription()),
            enumsResService.from(position.getEmploymentType()).getName(),
            enumsResService.from(position.getWorkArrangementType()).getName(),
            position.getWorkLocation(), position.getPublishedAt(), position.getTenant().getName(),
            TenantLogoStorage.publicUrl(position.getTenant().getJobPostingLogoPath(), publicLogoBaseUrl));
    }

    @Transactional(readOnly = true)
    public JobPositionCandidateRes findByPublicIdForCandidate(String publicId) {
        JobPosition position = findOpenPositionForCandidate(publicId);
        JobPositionCandidateRes result = JobPositionCandidateRes.from(position);
        result.setCompanyLogoUrl(TenantLogoStorage.publicUrl(position.getTenant().getJobPostingLogoPath(), publicLogoBaseUrl));
        result.setAppliedAt(candidateApplicationDates(List.of(position.getId())).get(position.getId()));
        return result;
    }

    private Map<Long, LocalDateTime> candidateApplicationDates(List<Long> positionIds) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (positionIds.isEmpty() || authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof LoggedInUserDetails user)
                || user.isDeactivated() || user.isLocked() || !user.hasPermission("jpsc")) {
            return Map.of();
        }
        Map<Long, LocalDateTime> dates = new HashMap<>();
        for (var date : jobApplicationRepository.findApplicationDates(user.getUserId(), positionIds)) {
            dates.put(date.getJobPositionId(), date.getAppliedAt());
        }
        return dates;
    }

    @Transactional(readOnly = true)
    public String findLogoForCandidate(String publicId) {
        return findOpenPositionForCandidate(publicId).getTenant().getJobPostingLogoPath();
    }

    private JobPosition findOpenPositionForCandidate(String publicId) {
        return jobPositionRepository.findByPublicIdAndStatusAndDeactivatedFalse(publicId, JobStatus.OPEN)
            .orElseThrow(() -> new InternalServerException(String.format("Job position not found: User: %s, Position: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
    }

}
