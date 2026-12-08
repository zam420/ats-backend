package com.deepconnect.ats.candidatepipeline;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.deepconnect.ats.candidatepipeline.controller.CandidatePipelineController;
import com.deepconnect.ats.candidatepipeline.service.CandidatePipelineService;
import com.deepconnect.ats.candidate.controller.CandidateApplicationController;
import com.deepconnect.ats.candidate.dto.CandidateResMin;
import com.deepconnect.ats.candidate.service.CandidateApplicationService;
import com.deepconnect.ats.candidatepipeline.dto.MoveCandidateReq;
import com.deepconnect.ats.candidatepipeline.dto.RejectCandidateReq;
import com.deepconnect.ats.jobapplication.enums.JobApplicationCloseType;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

class CandidateApplicationControllerTest {
    @TempDir Path root;

    @Test
    void evaluationDirectoryUsesCandidateEndpoint() throws Exception {
        var pipeline = mock(CandidatePipelineService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CandidateApplicationController(mock(CandidateApplicationService.class), pipeline)).build();
        mvc.perform(get("/api/candidate/evaluations/all")).andExpect(status().isOk());
        verify(pipeline).evaluationDirectory();
    }

    @Test
    void resumeIsAnUncacheableAttachment() throws Exception {
        var service = mock(CandidateApplicationService.class);
        var pipelineService = mock(CandidatePipelineService.class);
        Path file = Files.write(root.resolve("resume.pdf"), new byte[] {1, 2, 3});
        when(service.resume("candidate")).thenReturn(new CandidateApplicationService.Resume(file, "CV.pdf"));
        var mvc = MockMvcBuilders.standaloneSetup(new CandidateApplicationController(service, pipelineService)).build();
        mvc.perform(get("/api/candidate/candidate"))
                .andExpect(status().isOk());
        verify(service).get("candidate");
        mvc.perform(get("/api/candidate/candidate/resume"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/octet-stream"))
                .andExpect(content().bytes(new byte[] {1, 2, 3}))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void docPreviewUsesCandidateServiceAndIsNotCached() throws Exception {
        var service = mock(CandidateApplicationService.class);
        when(service.resumeDocHtml("candidate")).thenReturn("<p><b>Resume</b></p>");
        var mvc = MockMvcBuilders.standaloneSetup(new CandidateApplicationController(service, mock(CandidatePipelineService.class))).build();
        mvc.perform(get("/api/candidate/candidate/resume/doc-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("<p><b>Resume</b></p>"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        verify(service).resumeDocHtml("candidate");
    }

    @Test
    void moveAndRejectUseSingularCandidatePath() throws Exception {
        var service = mock(CandidatePipelineService.class);
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var mvc = MockMvcBuilders.standaloneSetup(new CandidatePipelineController(service))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        String base = "/api/pipeline/job/candidate/candidate";
        mvc.perform(post(base + "/move").contentType(MediaType.APPLICATION_JSON)
                .content("{\"from_stage_id\":\"first\",\"to_stage_id\":\"second\"}"))
                .andExpect(status().isOk());
        verify(service).move("job", "candidate", new MoveCandidateReq("first", "second"));
        mvc.perform(post(base + "/reject").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage_id\":\"first\",\"reason\":\"reason\",\"consider_for_other_openings\":true}"))
                .andExpect(status().isOk());
        verify(service).reject("job", "candidate", new RejectCandidateReq("first", "reason", true));
        mvc.perform(post(base + "/cancel-offer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage_id\":\"first\",\"reason\":\"reason\",\"consider_for_other_openings\":true}"))
                .andExpect(status().isOk());
        verify(service).cancelOffer("job", "candidate", new RejectCandidateReq("first", "reason", true));
        mvc.perform(post(base + "/not-joining").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage_id\":\"first\",\"consider_for_other_openings\":false}"))
                .andExpect(status().isOk());
        verify(service).notJoining("job", "candidate", new RejectCandidateReq("first", null, false));
        mvc.perform(post(base + "/not-joining").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage_id\":\"first\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void candidateListReturnsSwitcherNamesAndClosureWithoutExtraDetails() throws Exception {
        var application = new JobApplication();
        application.setPublicId("candidate");
        application.setFirstName("First");
        application.setLastName("Last");
        application.setPreferredName("Preferred");
        application.setClosed(true);
        application.setApplicationCloseType(JobApplicationCloseType.REJECTED);
        var service = mock(CandidateApplicationService.class);
        var pipelineService = mock(CandidatePipelineService.class);
        when(service.findAllAsList("job")).thenReturn(java.util.List.of(CandidateResMin.from(application)));
        var mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        var mvc = MockMvcBuilders.standaloneSetup(new CandidateApplicationController(service, pipelineService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        mvc.perform(get("/api/candidate/all/job"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].id").value("candidate"))
                .andExpect(jsonPath("$.result[0].name").value("Preferred Last"))
                .andExpect(jsonPath("$.result[0].application_close_type").value(0))
                .andExpect(jsonPath("$.result[0].email").doesNotExist());
        application.setPreferredName(null);
        application.setClosed(false);
        var dto = CandidateResMin.from(application);
        org.junit.jupiter.api.Assertions.assertEquals("First Last", dto.getName());
        org.junit.jupiter.api.Assertions.assertNull(dto.getApplicationCloseType());
    }
}
