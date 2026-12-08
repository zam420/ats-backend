package com.deepconnect.ats.aiscreening;

import java.util.List;

import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;

public final class AiScreening {
    private AiScreening() {}

    public record Answer(String question, List<String> values) {}

    public record Input(String jobTitle, String jobDescription, String resumeText, List<Answer> answers) {}

    public record Result(AIEvaluationType rating, String reason) {}

    public interface Client {
        Result evaluate(Input input);
    }
}
