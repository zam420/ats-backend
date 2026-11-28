-- Apply before deploying the cancelled round status.
UPDATE candidate_evaluation_round
SET status = 'CANCELLED', result = NULL
WHERE result = 'CANCELLED';

UPDATE candidate_evaluation_round
SET result = CASE result
    WHEN 'STRONG_YES' THEN 'STRONG_HIRE'
    WHEN 'YES' THEN 'HIRE'
    WHEN 'STRONG_NO' THEN 'STRONG_NO_HIRE'
    WHEN 'NO' THEN 'NO_HIRE'
    ELSE result END
WHERE result IN ('STRONG_YES', 'YES', 'STRONG_NO', 'NO');

UPDATE candidate_evaluation_feedback
SET result = CASE result
    WHEN 'STRONG_YES' THEN 'STRONG_HIRE'
    WHEN 'YES' THEN 'HIRE'
    WHEN 'STRONG_NO' THEN 'STRONG_NO_HIRE'
    WHEN 'NO' THEN 'NO_HIRE'
    ELSE result END
WHERE result IN ('STRONG_YES', 'YES', 'STRONG_NO', 'NO');
