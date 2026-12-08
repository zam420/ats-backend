# AI candidate screening

Handoff notes for continuing this feature on another machine.

## What it does
When a candidate submits a job application, a local LLM rates the fit and the result is shown as a thumbs up / thumbs down
on the candidate card of the pipeline board (`/job/pipeline/{id}`).

- Rating is stored in `job_application.ai_evaluation` (`AIEvaluationType`: NONE=0, STRONG_HIRE=1, HIRE=2, NO_HIRE=3, STRONG_NO_HIRE=4)
  with a short rationale in `job_application.ai_evaluation_reason` (migration `src/main/resources/sql/sprint_58.sql`).
- The board API exposes the numeric rating as `ai_evaluation` (`CandidateResBase`). The frontend
  (`frontend/src/views/jobPosition/CandidatePipeline.vue`) shows thumbs up for 1 and thumbs down for 4, below the round-progress radial
  (or in its place when there is none). Colors reuse `evaluationResultColor` (Hire / No Hire).
- It is a recommendation only. It never rejects or moves a candidate. Keep a human in the decision (AI hiring rules such as the EU AI Act apply).

## Flow
1. `JobApplicationService.submitForCandidate` publishes `AiScreeningRequestedEvent` after saving.
2. `AiScreeningService` (async, single-thread executor, after commit) extracts resume text (`ResumeTextExtractor`: PDF via PDFBox, DOCX/DOC via POI),
   builds the prompt from job title/description, resume and screening answers, and calls the client.
3. `OllamaScreeningClient` calls Ollama `/api/chat` with a JSON schema (`rating`, `reason`), temperature 0, thinking disabled.
4. Result is saved on the application. Any failure is logged and leaves the rating as NONE.

## Setup on the GPU machine
1. Install Ollama and run `ollama pull qwen3:14b` (Q4 build, about 9 GB; fits a 12 GB RTX 4070 with `num_ctx` 8192).
2. Apply `sprint_58.sql` (after `sprint_57.sql`) to the database.
3. Start the backend with `ATS_AI_SCREENING_ENABLED=true`. Optional: `ATS_AI_SCREENING_URL` (default `http://localhost:11434`),
   `ATS_AI_SCREENING_MODEL`, `ATS_AI_SCREENING_TIMEOUT` (seconds, default 180).
   Settings live under `ats.ai-screening` in `application.yml`.

On a machine without a GPU, leave it disabled (default), or point `ATS_AI_SCREENING_URL` at the GPU machine.

## Tests
`mvn '-Dtest=OllamaScreeningClientTest,CandidatePipelineApplicationTest' test` (response parsing, prompt building, submit flow).

## Possible next steps
- Prompt tuning against real resumes; rating calibration (what counts as STRONG).
- Show the rationale (`ai_evaluation_reason`) to reviewers, e.g. in the tooltip or candidate detail.
- Re-run screening when a job description changes; backfill existing applications.
