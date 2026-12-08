package com.deepconnect.ats.dashboard.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DashboardRes {
    private Change newJobs;
    private long activeJobs;
    private Change closedJobs;
    private Change newCandidates;
    private long activeApplications;
    private List<Stage> stages;
    private long rejected;
    private long offerCancelled;
    private long notJoined;
    private long onboarded;
    private EvaluationCounts evaluations;
    private EvaluationCounts myInterviews;

    @Data
    @AllArgsConstructor
    public static class EvaluationCounts {
        private long completed;
        private long pendingSchedules;
        private long scheduled;
        private long awaitingFeedback;
        private long pendingHiringDecision;
    }

    @Data
    public static class Change {
        private final long count;
        private final Long difference;
        private final Double percentage;

        public Change(long count, long previous) {
            this.count = count;
            this.difference = previous == 0 ? null : count - previous;
            this.percentage = previous == 0 ? null : (count - previous) * 100.0 / previous;
        }
    }

    @Data
    @AllArgsConstructor
    public static class Stage {
        private String name;
        private long count;
    }
}
