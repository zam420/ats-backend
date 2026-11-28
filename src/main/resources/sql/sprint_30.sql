-- Apply before deploying the renamed evaluation decisions.
UPDATE job_application SET evaluation_decision = 'HIRE' WHERE evaluation_decision = 'PASSED';
UPDATE job_application SET evaluation_decision = 'NO_HIRE' WHERE evaluation_decision = 'FAILED';
