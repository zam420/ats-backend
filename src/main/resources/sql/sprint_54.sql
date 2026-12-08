-- Apply after sprint_53.sql and before deploying evaluation completion tracking.
ALTER TABLE job_application
    ADD COLUMN evaluations_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN evaluations_completed_at DATETIME(6) NULL,
    ADD COLUMN is_evaluation_decision_pending BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN evaluation_decision_pending_on_user_id BIGINT NULL,
    ADD COLUMN evaluation_decision_pending_on_user_public_id VARCHAR(12) NULL,
    ADD COLUMN evaluation_decision_pending_on_user_name VARCHAR(255) NULL,
    ADD COLUMN closed_by_user_id BIGINT NULL,
    ADD COLUMN closed_by_user_public_id VARCHAR(12) NULL;

-- A cancelled round is terminal but does not itself constitute a completed evaluation.
UPDATE job_application a
JOIN (
    SELECT job_application_id,
           MAX(CASE WHEN status = 'COMPLETED' THEN status_changed_at END) AS completed_at
    FROM candidate_evaluation_round
    GROUP BY job_application_id
    HAVING SUM(status = 'COMPLETED') > 0
       AND SUM(status NOT IN ('COMPLETED', 'CANCELLED')) = 0
) completed ON completed.job_application_id = a.id
SET a.evaluations_completed = TRUE,
    a.evaluations_completed_at = completed.completed_at,
    a.is_evaluation_decision_pending = (a.evaluation_decision IS NULL AND NOT a.closed AND NOT a.is_onboarded)
WHERE a.evaluations_initialized = TRUE;

-- Historical completion timestamps can be NULL when old rounds have no status change time.
UPDATE job_application a
JOIN job_position j ON j.id = a.job_position_id
LEFT JOIN rbac_user manager
       ON manager.public_id = JSON_UNQUOTE(JSON_EXTRACT(j.hiring_managers, '$[0]'))
      AND manager.tenant_id = j.tenant_id AND manager.deactivated = FALSE AND manager.locked = FALSE
LEFT JOIN rbac_user owner ON owner.id = j.owner_id AND owner.tenant_id = j.tenant_id
SET a.evaluation_decision_pending_on_user_id = COALESCE(manager.id, owner.id),
    a.evaluation_decision_pending_on_user_public_id = COALESCE(manager.public_id, owner.public_id),
    a.evaluation_decision_pending_on_user_name = CASE WHEN manager.id IS NOT NULL
        THEN TRIM(CONCAT_WS(' ', manager.first_name, manager.last_name))
        ELSE TRIM(CONCAT_WS(' ', owner.first_name, owner.last_name)) END
WHERE a.is_evaluation_decision_pending = TRUE;
