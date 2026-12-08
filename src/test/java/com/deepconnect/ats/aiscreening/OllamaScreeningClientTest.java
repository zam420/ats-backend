package com.deepconnect.ats.aiscreening;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;

class OllamaScreeningClientTest {

    @Test
    void parsesStructuredModelReply() {
        String reply = "{\"message\":{\"content\":\"{\\\"rating\\\":\\\"STRONG_HIRE\\\",\\\"reason\\\":\\\"8 years of Java.\\\"}\"}}";
        var result = OllamaScreeningClient.parse(reply);
        assertEquals(AIEvaluationType.STRONG_HIRE, result.rating());
        assertEquals("8 years of Java.", result.reason());
    }

    @Test
    void rejectsUnknownOrMissingRatings() {
        assertThrows(IllegalStateException.class, () -> OllamaScreeningClient.parse(
                "{\"message\":{\"content\":\"{\\\"rating\\\":\\\"MAYBE\\\",\\\"reason\\\":\\\"x\\\"}\"}}"));
        assertThrows(IllegalStateException.class, () -> OllamaScreeningClient.parse("{\"message\":{\"content\":\"not json\"}}"));
    }

    @Test
    void promptTruncatesResumeAndIncludesAnswers() {
        var client = new OllamaScreeningClient("http://localhost:1", "m", 1, 10);
        String prompt = client.userPrompt(new AiScreening.Input("Dev", "Build things", "0123456789ABCDEF",
                List.of(new AiScreening.Answer("Visa?", List.of("Yes")))));
        assertTrue(prompt.contains("0123456789\n</resume>"));
        assertTrue(prompt.contains("Q: Visa?\nA: Yes"));
    }
}
