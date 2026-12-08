package com.deepconnect.ats.job.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import org.springframework.util.CollectionUtils;

import com.deepconnect.ats.evaluationplan.dto.EvaluationPlanRoundReqRes;

import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.recruitmentpipeline.dto.RecruitmentPipelineRoundReqRes;
import com.deepconnect.ats.screeningquestionsform.dto.ScreeningQuestionReqRes;
import com.deepconnect.ats.job.enums.JobQuestionsDisplayMode;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.enums.CurrencyType;
import com.deepconnect.ats.job.enums.ExpatSponsorshipType;

@Getter
@Setter
public class JobPositionDetailsRes extends JobPositionResBase {

    private List<String> recruiters;
    private List<String> hiringManagers;
    private String minSalary;
    private String maxSalary;
    private CurrencyType salaryCurrency;
    private ExpatSponsorshipType expatSponsorship;
    private JobQuestionsDisplayMode applicationQuestionsDisplayMode;
    private JobAutomatedEmails automatedEmails;
    private List<ScreeningQuestionReqRes> screeningQuestions;
    private List<RecruitmentPipelineRoundReqRes> recruitmentPipelineRounds;
    private List<EvaluationPlanRoundReqRes> evaluationPlanRounds;
    private JobStatus status;
    private String ownerId;
    private String ownerName;
    private long applicationCount;
    private String publicPath;

    protected JobPositionDetailsRes(JobPosition entity) {
        super(entity);
    }
    
    public static JobPositionDetailsRes from(JobPosition entity) {
        JobPositionDetailsRes res = new JobPositionDetailsRes(entity);
        copyDetails(entity, res);
        return res;
    }

    protected static void copyDetails(JobPosition entity, JobPositionDetailsRes res) {
        res.setRecruiters(entity.getRecruiters());
        res.setHiringManagers(entity.getHiringManagers());
        res.setMinSalary(entity.getMinSalary());
        res.setMaxSalary(entity.getMaxSalary());
        res.setSalaryCurrency(entity.getSalaryCurrency());
        res.setExpatSponsorship(entity.getExpatSponsorship());
        res.setApplicationQuestionsDisplayMode(entity.getApplicationQuestionsDisplayMode());
        res.setAutomatedEmails(JobAutomatedEmails.from(entity));
        if(!CollectionUtils.isEmpty(entity.getScreeningQuestions())) {
            res.setScreeningQuestions(entity.getScreeningQuestions().stream().map(ScreeningQuestionReqRes::from).toList());
        }
        if(!CollectionUtils.isEmpty(entity.getEvaluationPlanRounds())) {
            res.setEvaluationPlanRounds(entity.getEvaluationPlanRounds().stream().map(EvaluationPlanRoundReqRes::from).toList());
        }
        if(!CollectionUtils.isEmpty(entity.getRecruitmentPipelineRounds())) {
            res.setRecruitmentPipelineRounds(entity.getRecruitmentPipelineRounds().stream().map(RecruitmentPipelineRoundReqRes::from).toList());
        }
        res.setStatus(entity.getStatus());
        res.setOwnerId(entity.getOwnerPublicId());
        res.setPublicPath(publicPath(entity));
    }

    public static List<JobPositionDetailsRes> fromList(List<JobPosition> entities) {
        return entities.stream().map(JobPositionDetailsRes::from).toList();
    }
}
