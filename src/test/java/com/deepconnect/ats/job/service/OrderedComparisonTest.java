package com.deepconnect.ats.job.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.deepconnect.ats.evaluationplan.model.EvaluationPlanRoundBase;
import com.deepconnect.ats.evaluationplan.service.EvaluationPlanRoundHelper;
import com.deepconnect.ats.recruitmentpipeline.model.RecruitmentPipelineRoundBase;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineRoundHelper;
import com.deepconnect.ats.screeningquestionsform.model.ScreeningQuestionBase;
import com.deepconnect.ats.screeningquestionsform.service.ScreeningQuestionHelper;

class OrderedComparisonTest {
    @Test
    void recruitmentRoundsCompareByOrderWithoutMutatingInputs() {
        var first = new RecruitmentPipelineRoundBase();
        first.setOrder(1);
        first.setName("First");
        var second = new RecruitmentPipelineRoundBase();
        second.setOrder(2);
        second.setName("Second");
        var existing = new ArrayList<>(List.of(second, first));
        var incoming = List.of(first, second);

        assertTrue(RecruitmentPipelineRoundHelper.roundsEqual(existing, incoming));
        assertEquals(List.of(second, first), existing);
        var changed = new RecruitmentPipelineRoundBase();
        changed.setOrder(2);
        changed.setName("Changed");
        assertFalse(RecruitmentPipelineRoundHelper.roundsEqual(existing, List.of(first, changed)));
    }

    @Test
    void evaluationRoundsCompareByOrderAndStillCheckInterviewers() {
        var first = new EvaluationPlanRoundBase();
        first.setOrder(1);
        first.setInterviewers(List.of("a", "b"));
        var second = new EvaluationPlanRoundBase();
        second.setOrder(null);
        var existing = new ArrayList<>(List.of(second, first));

        assertTrue(EvaluationPlanRoundHelper.roundsEqual(existing, List.of(first, second)));
        assertEquals(List.of(second, first), existing);
        var changed = new EvaluationPlanRoundBase();
        changed.setOrder(1);
        changed.setInterviewers(List.of("b", "a"));
        assertFalse(EvaluationPlanRoundHelper.roundsEqual(existing, List.of(second, changed)));
    }

    @Test
    void questionsCompareByOrderAndStillCheckOptions() {
        var first = new ScreeningQuestionBase();
        first.setOrder(1);
        first.setOptions(List.of("yes", "no"));
        var second = new ScreeningQuestionBase();
        second.setOrder(2);
        var existing = new ArrayList<>(List.of(second, first));

        assertTrue(ScreeningQuestionHelper.questionsEqual(existing, List.of(first, second)));
        assertEquals(List.of(second, first), existing);
        var changed = new ScreeningQuestionBase();
        changed.setOrder(1);
        changed.setOptions(List.of("no", "yes"));
        assertFalse(ScreeningQuestionHelper.questionsEqual(existing, List.of(second, changed)));
    }
}
