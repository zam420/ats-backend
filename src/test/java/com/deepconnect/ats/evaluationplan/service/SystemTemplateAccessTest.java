package com.deepconnect.ats.evaluationplan.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.evaluationplan.model.EvaluationPlan;
import com.deepconnect.ats.recruitmentpipeline.model.RecruitmentPipeline;
import com.deepconnect.ats.recruitmentpipeline.service.RecruitmentPipelineAccessService;

class SystemTemplateAccessTest {
    private LoggedInUserDetails user(String... permissions) {
        return new LoggedInUserDetails(2L, 3L, "user", "user@example.test", "user", false, false,
                java.util.Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList());
    }

    @Test
    void evaluationSystemAdminCanReadAndWritePublicSystemTemplate() {
        EvaluationPlan plan = new EvaluationPlan();
        plan.setTenantId(1L);
        plan.setOwnerId(4L);
        plan.setIsPublicForAll(true);
        plan.setIsPublicForTenant(false);
        EvaluationPlanAccessService service = new EvaluationPlanAccessService();

        assertDoesNotThrow(() -> service.assertReadAccess(user("iptsa"), plan));
        assertDoesNotThrow(() -> service.assertWriteAccess(user("iptsa"), plan));
        assertDoesNotThrow(() -> service.assertReadAccess(user(), plan));
        assertThrows(InternalServerException.class, () -> service.assertWriteAccess(user(), plan));
        plan.setIsPublicForAll(false);
        assertThrows(InternalServerException.class, () -> service.assertReadAccess(user("iptsa"), plan));
    }

    @Test
    void pipelineSystemAdminCanReadAndWritePublicSystemTemplate() {
        RecruitmentPipeline plan = new RecruitmentPipeline();
        plan.setTenantId(1L);
        plan.setOwnerId(4L);
        plan.setIsPublicForAll(true);
        plan.setIsPublicForTenant(false);
        RecruitmentPipelineAccessService service = new RecruitmentPipelineAccessService();

        assertDoesNotThrow(() -> service.assertReadAccess(user("rptsa"), plan));
        assertDoesNotThrow(() -> service.assertWriteAccess(user("rptsa"), plan));
        assertDoesNotThrow(() -> service.assertReadAccess(user(), plan));
        assertThrows(InternalServerException.class, () -> service.assertWriteAccess(user(), plan));
        plan.setIsPublicForAll(false);
        assertThrows(InternalServerException.class, () -> service.assertReadAccess(user("rptsa"), plan));
    }
}
