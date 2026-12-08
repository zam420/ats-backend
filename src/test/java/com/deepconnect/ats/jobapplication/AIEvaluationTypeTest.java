package com.deepconnect.ats.jobapplication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Locale;
import java.util.ResourceBundle;

import org.junit.jupiter.api.Test;

import com.deepconnect.ats.jobapplication.enums.AIEvaluationType;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.fasterxml.jackson.databind.ObjectMapper;

class AIEvaluationTypeTest {
    @Test
    void defaultsToNoneAndSerializesEnumIdsLikeCloseType() throws Exception {
        JobApplication application = new JobApplication();
        assertEquals(AIEvaluationType.NONE, application.getAiEvaluation());
        ObjectMapper mapper = new ObjectMapper();
        for (AIEvaluationType value : AIEvaluationType.values()) {
            application.setAiEvaluation(value);
            assertEquals(Integer.toString(value.getId()), mapper.writeValueAsString(application.getAiEvaluation()));
        }
    }

    @Test
    void enumLabelsExistForEachSupportedLocale() {
        for (Locale locale : new Locale[] { Locale.US, Locale.GERMANY, Locale.FRANCE,
                new Locale("es", "ES"), new Locale("pt", "PT"), Locale.SIMPLIFIED_CHINESE }) {
            ResourceBundle bundle = ResourceBundle.getBundle("localization.enums.enums", locale);
            for (AIEvaluationType value : AIEvaluationType.values()) {
                assertNotNull(bundle.getString(value.getKey()));
            }
        }
    }

    @Test
    void migrationDefaultsExistingAndNewApplicationsAndRejectsNull() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:ai_evaluation");
                var statement = connection.createStatement();
                var migration = getClass().getResourceAsStream("/sql/sprint_55.sql")) {
            assertNotNull(migration);
            statement.execute("CREATE TABLE job_application (id BIGINT PRIMARY KEY)");
            statement.execute("INSERT INTO job_application (id) VALUES (1)");
            statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
            statement.execute("INSERT INTO job_application (id) VALUES (2)");
            try (var result = statement.executeQuery("SELECT ai_evaluation FROM job_application ORDER BY id")) {
                assertTrue(result.next());
                assertEquals("NONE", result.getString(1));
                assertTrue(result.next());
                assertEquals("NONE", result.getString(1));
                assertFalse(result.next());
            }
            assertThrows(SQLException.class,
                    () -> statement.execute("INSERT INTO job_application (id, ai_evaluation) VALUES (3, NULL)"));
        }
    }
}
