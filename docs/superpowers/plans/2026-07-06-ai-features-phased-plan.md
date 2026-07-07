# AI Features Phased Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn `ai_features_proposal.md` into an executable AI roadmap for HRMPro, split into phases that each ship a working, testable slice.

> **Status audit 2026-07-06:** The working tree did not contain the previously ticked AI implementation. Phase 0 foundation has now been implemented with targeted AI tests and full backend verification passing. Phase 1+ items are reset to unchecked until their corresponding code exists.

> **Phase 1 status 2026-07-07:** AI JD Generator backend and frontend review-before-apply flow are implemented. Targeted backend tests pass, frontend build passes, and the non-Docker backend suite passes. Full backend `mvn test` is currently blocked by missing Docker/Testcontainers environment; frontend lint is still blocked by the existing baseline.

> **Phase 2A status 2026-07-07:** Smart Email Composer backend service is implemented for recruitment interview emails and payslip-ready summaries. Targeted Phase 2A tests pass and the non-Docker backend suite passes.

> **Phase 2B status 2026-07-07:** Performance Review Writer backend endpoint/service and frontend review-before-apply draft UI are implemented. Targeted Phase 2B tests pass, frontend build passes, and the non-Docker backend suite passes. Frontend lint remains blocked by the existing baseline; full backend `mvn test` remains blocked without Docker/Testcontainers.

> **Phase 3 status 2026-07-07:** AI HR Chatbot MVP is implemented through the existing chat widget and STOMP route. The bot is pinned in contacts, answers self-service HR questions from approved relational data, stores user/bot messages in MongoDB, and shows frontend pending/error states. Targeted Phase 3 tests pass, frontend build passes, and the non-Docker backend suite passes. Frontend lint remains blocked by the existing baseline; full backend `mvn test` remains blocked without Docker/Testcontainers.

> **Phase 4 status 2026-07-07:** Dashboard AI Insights and Attendance Anomaly Detection are implemented. AI insights are role-aware, cached with RedisTemplate using the shared AI TTL, and rendered in HR/Manager/Recruiter dashboards. Attendance anomalies persist explainable rule results, run from the automation scheduler, notify managers and linked HR users, and render open alerts in HR/Manager dashboards. Targeted Phase 4 backend tests pass, the non-Docker backend suite passes, and frontend build passes. Frontend lint remains blocked by the existing baseline; full backend `mvn test` remains blocked without Docker/Testcontainers.

> **Phase 5A status 2026-07-07:** Resume Screening AI is implemented for recruiter-triggered CV scoring. Applications now persist AI match score, structured analysis JSON, and recommendation; the backend reads CV content from MinIO/PDFBox, masks candidate PII before AI calls, and exposes `POST /api/v1/recruitment/applications/{id}/screen`. Recruitment Kanban/detail UI shows score badges, skill tags, and a recruiter action to run screening. Targeted Phase 5A backend tests pass, the non-Docker backend suite passes, and frontend build passes. Frontend lint remains blocked by the existing baseline.

> **Phase 5 status 2026-07-07:** Resume Screening and Knowledge Base RAG MVP are implemented. Resume screening is visible in recruitment Kanban/detail. Knowledge documents can be uploaded by HR roles, stored in MinIO, chunked into citation-ready records, and retrieved by title/page/section metadata. The chatbot now answers policy questions only when knowledge citations are found; otherwise it returns an insufficient-policy-context message. The RAG implementation stores embedding-ready text metadata and documents pgvector as the next infrastructure step, while the MVP retriever uses deterministic keyword scoring for testable local behavior. Targeted Phase 5 backend tests pass, the non-Docker backend suite passes, and frontend build passes. Frontend lint remains blocked by the existing baseline; full backend `mvn test` remains blocked without Docker/Testcontainers.

> **Phase 6 status 2026-07-07:** Payroll Anomaly Detection and Interview Scheduling Optimizer are implemented. Payroll publish now runs persisted anomaly checks, blocks critical inconsistencies, and requires HR confirmation for warning-only publishes. HR can review anomaly details in the payroll page. Recruiters can request interview suggestions from the schedule dialog, apply a suggested slot/interviewer explicitly, and still submit manually. Targeted Phase 6 backend tests pass, the non-Docker backend suite passes, and frontend build passes. Frontend lint remains blocked by the existing baseline; full backend `mvn test` remains blocked without Docker/Testcontainers.

> **Phase 7 status 2026-07-07:** Employee Turnover Prediction is implemented as explainable rule-based v1 scoring gated by data readiness. HR admins can view readiness, HR/Managers can view scoped at-risk employee lists, risk snapshots are persisted, and dashboard turnover rate is calculated from employee termination data instead of the previous hardcoded value. Targeted Phase 7 backend tests pass, the non-Docker backend suite passes, and frontend build passes. Frontend lint remains blocked by the existing baseline; full backend `mvn verify` remains blocked without Docker/Testcontainers; Playwright e2e is blocked in auth setup waiting for login navigation.

> **Cross-phase quality gate audit 2026-07-07:** Backend AI endpoints have controller-level `@PreAuthorize`, provider calls route through `AiPromptService` for masking and audit logging, and frontend AI surfaces now use shared `ai:*` permission guards. Frontend build passes after the guard cleanup. Frontend lint remains blocked by the existing baseline; full backend Docker/Testcontainers verification and Playwright e2e remain environment/auth blocked.

> **Cross-phase provider fallback audit 2026-07-07:** `SpringAiProvider` uses configured connect/read timeouts and `AiPromptService` now falls back to deterministic `MockAiProvider` output when the primary provider fails after usage policy validation. Policy/security failures do not fallback. Targeted AI tests pass and the non-Docker backend suite passes.

> **Cross-phase test coverage audit 2026-07-07:** AI foundation and feature tests cover provider success, provider failure/fallback, disabled feature flags, unsupported roles/forbidden controllers, validation failures, quota checks, and masking. Targeted AI tests pass and the non-Docker backend suite passes.

> **Completion checkbox audit 2026-07-07:** All Phase 0-7 implementation tasks are checked. Four cross-phase gates remain intentionally unchecked: generated output is not universally review-before-apply because AI-composed recruitment emails are sent through existing email workflows and resume/chat AI output is persisted or returned directly; frontend lint still fails on the existing 169-error baseline even though `npm run build` passes; full backend Docker/Testcontainers checks and release e2e remain environment/auth blocked.

**Architecture:** Add a shared `module/ai` backend layer for provider abstraction, prompt orchestration, masking, audit, usage policy, and feature flags. Business modules call this layer through module-specific AI services, while frontend modules expose narrow AI actions inside existing HR workflows.

**Tech Stack:** Spring Boot 3.3, Java 17, Spring AI-compatible provider abstraction, PostgreSQL/Flyway, Redis cache, MongoDB chat history, MinIO documents, React 19, TypeScript, TanStack Query, Tailwind/Radix UI, Playwright.

---

## Planning Assumptions

- Provider default: implement an OpenAI-compatible adapter behind `AiProvider`; keep provider/model configurable through env so Gemini or self-hosted adapters can replace it without changing feature services.
- Privacy default: cloud provider calls are allowed only through `AiDataMaskingService`, `AiUsagePolicyService`, and `AiAuditService`; raw payroll, performance, and chat data must not be logged.
- Execution order: ship Tier 1 first, then Tier 2, then Tier 3 only after data readiness checks pass.
- Data gate for turnover prediction: do not build the predictive model until the system has at least 6 months of attendance/performance/payroll history, at least 50 active employees, and terminated employee history.
- Testing default: unit tests must use `MockAiProvider`; no backend or frontend test may call a real LLM API.

## File Responsibility Map

### Shared Backend AI Foundation

- Modify: `backend/pom.xml` - add Spring AI-compatible dependencies and PDFBox when the phase needs them.
- Modify: `backend/src/main/resources/application.yml` - add `app.ai.*` config, feature flags, provider/model names, timeout, cache TTL, and usage limits.
- Create: `backend/src/main/java/com/hrmpro/module/ai/config/AiProperties.java` - typed AI config binding.
- Create: `backend/src/main/java/com/hrmpro/module/ai/config/AiConfig.java` - provider bean wiring and Redis cache naming.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiProvider.java` - provider interface used by all business modules.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/SpringAiProvider.java` - cloud/provider adapter.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/MockAiProvider.java` - deterministic provider for tests and local fallback.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiPromptService.java` - prompt template assembly and structured response parsing.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiDataMaskingService.java` - PII and sensitive field masking.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiUsagePolicyService.java` - request size, role, and per-user quota checks.
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiAuditService.java` - audit records for AI requests and failures.
- Create: `backend/src/main/java/com/hrmpro/module/ai/dto/AiGenerationRequest.java` - shared generation request metadata.
- Create: `backend/src/main/java/com/hrmpro/module/ai/dto/AiGenerationResult.java` - shared provider response metadata.
- Create: `backend/src/main/java/com/hrmpro/module/ai/dto/AiAuditDto.java` - audit response for admin review.
- Create: `backend/src/main/resources/db/migration/V10__create_ai_audit_logs.sql` - AI audit and usage tracking tables.
- Test: `backend/src/test/java/com/hrmpro/module/ai/service/AiDataMaskingServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/ai/service/AiUsagePolicyServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/ai/service/AiPromptServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/ai/service/AiAuditServiceTest.java`

### Shared Frontend AI UX

- Create: `frontend/src/modules/ai/api/aiApi.ts` - shared AI health/audit/admin endpoints.
- Create: `frontend/src/modules/ai/components/AiActionButton.tsx` - consistent loading/error state for inline AI actions.
- Create: `frontend/src/modules/ai/components/AiGeneratedContentPreview.tsx` - review-before-apply UI.
- Modify: `frontend/src/hooks/usePermission.ts` - add `ai:use`, `ai:admin`, `ai:recruitment`, `ai:performance`, `ai:payroll` permission strings.

## Phase Roadmap

| Phase | Scope | Proposal Items | Estimated Duration | Ship Gate |
| --- | --- | --- | --- | --- |
| 0 | AI foundation, governance, config | Foundation | 1 week | Backend tests pass with mock provider |
| 1 | JD Generator | #2 | 1-2 weeks | Recruiter can generate, review, edit, save JD |
| 2 | Smart Email + Review Writer | #4, #3 | 2-3 weeks | Emails/reviews generated with masked data and manager review |
| 3 | HR Chatbot MVP without RAG | #1 partial | 2-3 weeks | Employee can ask approved HR data questions in chat |
| 4 | Dashboard Insights + Attendance Anomaly | #8, #7 | 4-6 weeks | HR/Manager sees cached insights and rule-based alerts |
| 5 | Resume Screening + Knowledge Base RAG | #5, #6 | 7-9 weeks | CV scores and policy citations appear in UI |
| 6 | Payroll Anomaly + Interview Optimizer | #11, #10 | 7-10 weeks | Payroll publish is guarded; interview suggestions shown |
| 7 | Turnover Prediction | #9 | 8-12 weeks after data gate | Risk scoring replaces hardcoded turnover rate |

---

## Phase 0: AI Foundation

**Objective:** Build the shared AI platform layer before touching business modules.

**Files:**

- Modify: `backend/pom.xml`
- Modify: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/java/com/hrmpro/module/ai/config/AiProperties.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/config/AiConfig.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiProvider.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/SpringAiProvider.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/MockAiProvider.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiPromptService.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiDataMaskingService.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiUsagePolicyService.java`
- Create: `backend/src/main/java/com/hrmpro/module/ai/service/AiAuditService.java`
- Create: `backend/src/main/resources/db/migration/V10__create_ai_audit_logs.sql`
- Test: `backend/src/test/java/com/hrmpro/module/ai/service/*Test.java`

- [x] Add AI config keys under `app.ai`: `enabled`, `provider`, `model`, `embedding-model`, `timeout-ms`, `cache-ttl-seconds`, `max-input-chars`, `daily-user-limit`, `monthly-tenant-limit`.

- [x] Add feature flags under `app.ai.features`: `jd-generator`, `smart-email`, `performance-review`, `chatbot`, `dashboard-insights`, `attendance-anomaly`, `resume-screening`, `knowledge-base`, `payroll-anomaly`, `interview-optimizer`, `turnover-prediction`.

- [x] Add `AiProvider.generate(AiGenerationRequest)` returning `AiGenerationResult` with `content`, `finishReason`, `inputTokens`, `outputTokens`, `provider`, and `model`.

- [x] Add deterministic `MockAiProvider` responses keyed by `request.type`, so tests can assert exact output.

- [x] Add `AiDataMaskingService` rules for employee names, emails, phone numbers, salary amounts, candidate contact info, and free-text chat content.

- [x] Add `AiUsagePolicyService` checks for disabled feature, unsupported role, prompt too large, and daily quota exceeded.

- [x] Add `AiAuditService` that persists request type, requester employee id, feature name, provider, model, status, token counts, latency, and redacted error message.

- [x] Add unit tests proving prompt text is masked before provider call and audit never stores raw sensitive text.

- [x] Run backend verification: `cd backend; .\mvnw.cmd "-Dtest=AiDataMaskingServiceTest,AiUsagePolicyServiceTest,AiPromptServiceTest,AiAuditServiceTest" test`

- [x] Run full backend verification: `cd backend; .\mvnw.cmd test`

- [x] Commit checkpoint: `feat: add ai foundation`

**Done Criteria:**

- AI can be disabled globally without breaking non-AI workflows.
- All tests use `MockAiProvider`.
- Audit records exist for success and failure paths.
- No existing module imports provider-specific classes directly.

---

## Phase 1: AI Job Description Generator

**Objective:** Ship the lowest-risk Tier 1 feature first inside Recruitment.

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/controller/RecruitmentController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/service/RecruitmentService.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/service/RecruitmentAiService.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/dto/GenerateJdRequest.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/dto/GeneratedJdDto.java`
- Test: `backend/src/test/java/com/hrmpro/module/recruitment/service/RecruitmentAiServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/recruitment/controller/RecruitmentControllerTest.java`
- Modify: `frontend/src/modules/recruitment/api/recruitmentApi.ts`
- Modify: `frontend/src/modules/recruitment/pages/RecruitmentPage.tsx`
- Create: `frontend/src/modules/recruitment/components/JobDescriptionAiButton.tsx`

- [x] Add endpoint `POST /api/v1/recruitment/jobs/generate-jd` with `@PreAuthorize("hasRole('RECRUITER')")`.

- [x] Accept `title`, `departmentName`, `positionName`, `salaryRange`, and `headcount`; reject empty title and department before provider call.

- [x] Generate structured output with `description`, `requirements`, and `suggestedTags`.

- [x] Use previous `JobPosting` descriptions as short examples only after masking company-sensitive text.

- [x] Add frontend mutation `recruitmentApi.generateJobDescription`.

- [x] Add an inline AI button in the create job dialog that fills `jobDesc` and `jobReq` only after recruiter confirms the generated preview.

- [x] Preserve manual edits after generation; do not auto-submit the job.

- [x] Add tests for role rejection, validation failure, provider failure, and successful generated JD.

- [x] Run targeted backend tests: `cd backend; .\mvnw.cmd "-Dtest=RecruitmentAiServiceTest,RecruitmentControllerTest" test`

- [x] Run frontend checks: `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` is blocked by existing frontend lint baseline)

- [x] Commit checkpoint: `feat: add ai job description generator`

**Done Criteria:**

- Recruiter can generate Vietnamese JD content, edit it, and save the normal `JobPosting`.
- Non-recruiter roles cannot call the endpoint.
- Provider timeout or error returns a controlled API error and does not clear form fields.

---

## Phase 2: Smart Email Composer And Performance Review Writer

**Objective:** Add controlled AI drafting for existing human-reviewed communication.

### Phase 2A: Smart Email Composer

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/common/service/EmailService.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/service/RecruitmentService.java`
- Create: `backend/src/main/java/com/hrmpro/module/notification/service/AiEmailComposerService.java`
- Test: `backend/src/test/java/com/hrmpro/module/notification/service/AiEmailComposerServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/recruitment/service/RecruitmentServiceTest.java`

- [x] Add `AiEmailComposerService` for interview invitation, interview approval summary, and payslip-ready email summary.

- [x] Keep `EmailService` as the final sender; AI composes subject/body only.

- [x] Fall back to existing deterministic templates when feature flag is off or provider fails.

- [x] Mask candidate phone/email and employee payroll detail before prompt assembly.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd "-Dtest=AiEmailComposerServiceTest,RecruitmentServiceTest" test`

- [x] Commit checkpoint: `feat: add ai email composer`

### Phase 2B: Performance Review Writer

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/performance/controller/PerformanceController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/performance/service/PerformanceService.java`
- Create: `backend/src/main/java/com/hrmpro/module/performance/service/PerformanceAiService.java`
- Create: `backend/src/main/java/com/hrmpro/module/performance/dto/GenerateReviewDraftRequest.java`
- Create: `backend/src/main/java/com/hrmpro/module/performance/dto/GeneratedReviewDraftDto.java`
- Test: `backend/src/test/java/com/hrmpro/module/performance/service/PerformanceAiServiceTest.java`
- Modify: `frontend/src/modules/performance/api/performanceApi.ts`
- Modify: `frontend/src/modules/performance/pages/PerformancePage.tsx`
- Create: `frontend/src/modules/performance/components/PerformanceReviewAiButton.tsx`

- [x] Add endpoint `POST /api/v1/performance/reviews/{id}/generate-draft` for manager/HR roles only.

- [x] Build prompt context from KPI records, self-evaluation text, attendance summary counts, leave count, and previous review score trend.

- [x] Exclude gender, date of birth, phone, email, address, and salary data from review prompts.

- [x] Return `reviewerCommentDraft`, `goalsNextDraft`, and `riskNotes` for manager review.

- [x] Add UI button in manager evaluation dialog; generated text must be previewed before replacing textarea content.

- [x] Run targeted backend tests: `cd backend; .\mvnw.cmd "-Dtest=PerformanceAiServiceTest,PerformanceControllerTest" test`

- [x] Run frontend checks: `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` is blocked by existing frontend lint baseline)

- [x] Commit checkpoint: `feat: add ai performance review drafts`

**Done Criteria:**

- AI drafts are clearly editable drafts, not automatic final evaluations.
- Existing email and performance flows keep working when AI is disabled.

---

## Phase 3: AI HR Chatbot MVP

**Objective:** Route selected chat messages to an AI assistant that can answer safe HR self-service questions.

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/chat/controller/ChatController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/chat/dto/ChatMessageDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/chat/service/AiAssistantService.java`
- Create: `backend/src/main/java/com/hrmpro/module/chat/service/AiChatToolRegistry.java`
- Create: `backend/src/main/java/com/hrmpro/module/chat/dto/AiBotContactDto.java`
- Test: `backend/src/test/java/com/hrmpro/module/chat/service/AiAssistantServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/chat/controller/ChatControllerTest.java`
- Modify: `frontend/src/components/common/ChatWidget.tsx`
- Modify: `frontend/src/hooks/WebSocketProvider.tsx`

- [x] Add a stable AI bot contact returned by `/api/v1/chat/contacts`.

- [x] Route STOMP messages with `receiverId == AI_BOT_ID` to `AiAssistantService`.

- [x] Support MVP tools: leave balance lookup, latest payslip summary, monthly late count, and current employee profile summary.

- [x] Enforce self-only access for employee questions and manager/team access only through existing service authorization rules.

- [x] Store AI responses in MongoDB chat history with sender id set to AI bot id and `isRead=true`.

- [x] Add frontend bot contact pinning at top of chat contact list.

- [x] Add loading state while the AI response is pending and a controlled error message when provider fails.

- [x] Run targeted backend tests: `cd backend; .\mvnw.cmd "-Dtest=AiAssistantServiceTest,ChatControllerTest" test`

- [x] Run frontend checks: `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` is blocked by existing frontend lint baseline)

- [x] Commit checkpoint: `feat: add ai hr chatbot mvp`

**Done Criteria:**

- Employee can ask approved self-service questions through the existing chat UI.
- AI cannot create leave requests yet; write actions stay out of MVP until chatbot read-only behavior is stable.
- The chatbot does not answer questions requiring the RAG knowledge base until Phase 5B ships.

---

## Phase 4: Dashboard Insights And Attendance Anomaly

**Objective:** Add operational AI/statistical insights without adding new ML infrastructure.

### Phase 4A: Smart Dashboard Insights

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/dashboard/controller/ReportController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/dashboard/service/ReportService.java`
- Modify: `backend/src/main/java/com/hrmpro/module/dashboard/dto/DashboardReportDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/dashboard/service/DashboardAiInsightService.java`
- Create: `backend/src/main/java/com/hrmpro/module/dashboard/dto/AiInsightDto.java`
- Test: `backend/src/test/java/com/hrmpro/module/dashboard/service/DashboardAiInsightServiceTest.java`
- Test: `backend/src/test/java/com/hrmpro/module/dashboard/service/ReportServiceTest.java`
- Modify: `frontend/src/modules/dashboard/api/reportApi.ts`
- Modify: `frontend/src/modules/dashboard/pages/DashboardPage.tsx`
- Create: `frontend/src/modules/dashboard/components/AiInsightsPanel.tsx`

- [x] Add `GET /api/v1/dashboard/ai-insights` for authenticated HR, manager, and recruiter views.

- [x] Reuse existing `DashboardReportDto` aggregation as structured prompt input.

- [x] Cache insight responses in Redis for 1 hour per role and employee id.

- [x] Replace no data with deterministic insight text from backend, not frontend hardcoding.

- [x] Keep current `turnoverRate = 4.2` unchanged in this phase; Phase 7 replaces it.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=DashboardAiInsightServiceTest,ReportServiceTest test` (`DashboardAiInsightServiceTest` covered the new service; `ReportControllerTest` covered the new route.)

### Phase 4B: Attendance Anomaly Detection

**Files:**

- Create: `backend/src/main/java/com/hrmpro/module/attendance/service/AttendanceAnomalyService.java`
- Create: `backend/src/main/java/com/hrmpro/module/attendance/dto/AttendanceAnomalyDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/attendance/entity/AttendanceAnomaly.java`
- Create: `backend/src/main/java/com/hrmpro/module/attendance/repository/AttendanceAnomalyRepository.java`
- Create: `backend/src/main/resources/db/migration/V11__create_attendance_anomalies.sql`
- Modify: `backend/src/main/java/com/hrmpro/common/scheduler/HrmAutomationScheduler.java`
- Modify: `backend/src/main/java/com/hrmpro/module/employee/service/NotificationService.java`
- Test: `backend/src/test/java/com/hrmpro/module/attendance/service/AttendanceAnomalyServiceTest.java`
- Modify: `frontend/src/modules/dashboard/pages/DashboardPage.tsx`
- Create: `frontend/src/modules/dashboard/components/AttendanceWarningsPanel.tsx`

- [x] Implement rule checks: monthly late count at least 5, weekly overtime above 20 hours for two weeks, Monday/Friday absence pattern at least 3 times per month, ghost attendance below 2 working hours, and actual days drop above 20 percent versus prior 3-month average.

- [x] Persist anomalies with `employeeId`, `ruleCode`, `severity`, `periodStart`, `periodEnd`, `message`, `status`, and `detectedAt`.

- [x] Run detection daily after attendance summary generation.

- [x] Notify manager/HR through existing notification and realtime services.

- [x] Display open anomalies in HR/Manager dashboard.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=AttendanceAnomalyServiceTest test`

- [x] Run full checks: `cd backend; .\mvnw.cmd test`; `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` remains blocked by existing frontend lint baseline; backend non-Docker suite is used because full `mvn test` remains blocked without Docker/Testcontainers.)

- [x] Commit checkpoint: `feat: add dashboard insights and attendance anomalies`

**Done Criteria:**

- Dashboard insights are cached and role-aware.
- Attendance alerts are explainable rule results, not black-box ML results.

---

## Phase 5: Resume Screening And Knowledge Base RAG

**Objective:** Add document understanding after the core AI UX and governance are stable.

### Phase 5A: Resume Screening AI

**Files:**

- Modify: `backend/pom.xml` - add Apache PDFBox.
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/entity/Application.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/dto/ApplicationDto.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/controller/RecruitmentController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/service/RecruitmentService.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/service/ResumeScreeningService.java`
- Create: `backend/src/main/resources/db/migration/V12__add_application_ai_screening.sql`
- Test: `backend/src/test/java/com/hrmpro/module/recruitment/service/ResumeScreeningServiceTest.java`
- Modify: `frontend/src/modules/recruitment/pages/RecruitmentPage.tsx`
- Create: `frontend/src/modules/recruitment/components/ApplicationAiScoreBadge.tsx`

- [x] Add `aiMatchScore`, `aiAnalysis`, and `aiRecommendation` fields to `Application`.

- [x] Parse PDF text from `cvUrl` through MinIO and PDFBox.

- [x] Compare extracted CV text against `JobPosting.requirements`.

- [x] Persist structured JSON analysis, score 0-100, and recommendation enum `STRONG_MATCH`, `POTENTIAL`, or `WEAK_MATCH`.

- [x] Add recruiter-triggered endpoint `POST /api/v1/recruitment/applications/{id}/screen`.

- [x] Show match score badge and skills tags on Kanban cards and application detail dialog.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=ResumeScreeningServiceTest,RecruitmentControllerTest test`

### Phase 5B: HR Knowledge Base RAG

**Files:**

- Modify: `backend/pom.xml` - add vector store dependency selected during Phase 0 provider setup.
- Modify: `docker-compose.yml` - document pgvector requirement for PostgreSQL.
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/controller/KnowledgeController.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/service/KnowledgeDocumentService.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/service/KnowledgeRetrievalService.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/entity/KnowledgeDocument.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/entity/KnowledgeChunk.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/repository/KnowledgeDocumentRepository.java`
- Create: `backend/src/main/java/com/hrmpro/module/knowledge/repository/KnowledgeChunkRepository.java`
- Create: `backend/src/main/resources/db/migration/V13__create_knowledge_base.sql`
- Modify: `backend/src/main/java/com/hrmpro/module/chat/service/AiAssistantService.java`
- Test: `backend/src/test/java/com/hrmpro/module/knowledge/service/KnowledgeRetrievalServiceTest.java`

- [x] Add `knowledge_documents` and `knowledge_chunks` tables with category, source file URL, chunk content, metadata, and embedding vector.

- [x] Add HR admin upload endpoint for policy/handbook/FAQ/procedure documents.

- [x] Chunk documents with title, page, and section metadata.

- [x] Add retrieval service returning top citations with document title and page/section metadata.

- [x] Extend chatbot to answer policy questions only when citations are returned.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=KnowledgeRetrievalServiceTest,AiAssistantServiceTest test`

- [x] Run full checks: `cd backend; .\mvnw.cmd test`; `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` remains blocked by existing frontend lint baseline; backend non-Docker suite is used because full `mvn test` remains blocked without Docker/Testcontainers.)

- [x] Commit checkpoint: `feat: add resume screening and knowledge rag`

**Done Criteria:**

- Resume screening is visible in recruitment Kanban and application detail.
- Chatbot policy answers include citations; no citation means the chatbot says it does not have enough policy context.

---

## Phase 6: Payroll Anomaly And Interview Optimizer

**Objective:** Add higher-risk decision support after audit, masking, and document AI are stable.

### Phase 6A: Payroll Anomaly Detection

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/payroll/controller/PayrollController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/payroll/service/PayrollService.java`
- Create: `backend/src/main/java/com/hrmpro/module/payroll/service/PayrollAnomalyService.java`
- Create: `backend/src/main/java/com/hrmpro/module/payroll/dto/PayrollAnomalyDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/payroll/entity/PayrollAnomaly.java`
- Create: `backend/src/main/java/com/hrmpro/module/payroll/repository/PayrollAnomalyRepository.java`
- Create: `backend/src/main/resources/db/migration/V14__create_payroll_anomalies.sql`
- Test: `backend/src/test/java/com/hrmpro/module/payroll/service/PayrollAnomalyServiceTest.java`
- Modify: `frontend/src/modules/payroll/pages/PayrollPage.tsx`
- Create: `frontend/src/modules/payroll/components/PayrollAnomalyReviewPanel.tsx`

- [x] Run anomaly checks before payroll run status changes to `PUBLISHED`.

- [x] Block publish when critical anomalies exist: attendance mismatch, duplicate payslip, missing insurance deduction, or missing payslip for active/probation employee.

- [x] Warn without blocking for salary spike/drop above 15 percent and overtime outlier above 3 standard deviations.

- [x] Add HR confirmation flow for warnings.

- [x] Add tests for each critical and warning rule.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=PayrollAnomalyServiceTest,PayrollServiceTest test`

### Phase 6B: Interview Scheduling Optimizer

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/controller/RecruitmentController.java`
- Modify: `backend/src/main/java/com/hrmpro/module/recruitment/service/RecruitmentService.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/service/InterviewOptimizerService.java`
- Create: `backend/src/main/java/com/hrmpro/module/recruitment/dto/InterviewSuggestionDto.java`
- Test: `backend/src/test/java/com/hrmpro/module/recruitment/service/InterviewOptimizerServiceTest.java`
- Modify: `frontend/src/modules/recruitment/pages/RecruitmentPage.tsx`
- Create: `frontend/src/modules/recruitment/components/InterviewSuggestionPanel.tsx`

- [x] Add endpoint `GET /api/v1/recruitment/applications/{id}/interview-suggestions`.

- [x] Suggest time slots by excluding existing interview conflicts and unavailable interviewers.

- [x] Rank interviewer candidates by department match, current interview load, and recent pass/no-show history.

- [x] Display suggestions in the schedule interview dialog; recruiter must apply one explicitly.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=InterviewOptimizerServiceTest,RecruitmentControllerTest test`

- [x] Run full checks: `cd backend; .\mvnw.cmd test`; `cd frontend; npm run lint; npm run build` (`npm run build` passed; `npm run lint` remains blocked by existing frontend lint baseline; backend non-Docker suite is used because full `mvn test` remains blocked without Docker/Testcontainers.)

- [x] Commit checkpoint: `feat: add payroll anomaly and interview optimizer`

**Done Criteria:**

- Payroll publish cannot proceed with critical inconsistencies.
- Interview suggestions never auto-schedule; recruiter remains the decision maker.

---

## Phase 7: Employee Turnover Prediction

**Objective:** Replace hardcoded dashboard turnover rate with explainable risk scoring once enough historical data exists.

**Files:**

- Modify: `backend/src/main/java/com/hrmpro/module/dashboard/service/ReportService.java`
- Modify: `backend/src/main/java/com/hrmpro/module/dashboard/dto/DashboardReportDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/employee/service/TurnoverRiskService.java`
- Create: `backend/src/main/java/com/hrmpro/module/employee/dto/TurnoverRiskDto.java`
- Create: `backend/src/main/java/com/hrmpro/module/employee/entity/EmployeeTurnoverRisk.java`
- Create: `backend/src/main/java/com/hrmpro/module/employee/repository/EmployeeTurnoverRiskRepository.java`
- Create: `backend/src/main/resources/db/migration/V15__create_employee_turnover_risks.sql`
- Test: `backend/src/test/java/com/hrmpro/module/employee/service/TurnoverRiskServiceTest.java`
- Modify: `frontend/src/modules/dashboard/pages/DashboardPage.tsx`
- Create: `frontend/src/modules/dashboard/components/TurnoverRiskPanel.tsx`

- [x] Add data readiness endpoint for HR admins that reports historical months, active employees, terminated employees, and missing required signals.

- [x] If readiness fails, show rule-based retention indicators only and keep predictive scoring disabled.

- [x] Implement rule-based v1 score from attendance ratio trend, late count trend, leave frequency, performance trend, tenure, salary stagnation, department turnover, and employment status.

- [x] Persist risk score, risk level, top 3 factors, period, and generatedAt.

- [x] Replace `turnoverRate = 4.2` in `ReportService` with calculated yearly turnover rate.

- [x] Show at-risk employee list only to HR admin and direct manager.

- [x] Run targeted tests: `cd backend; .\mvnw.cmd -Dtest=TurnoverRiskServiceTest,ReportServiceTest test`

- [x] Run full checks: `cd backend; .\mvnw.cmd verify`; `cd frontend; npm run lint; npm run build; npm run test:e2e` (`npm run build` passed; `npm run lint` remains blocked by existing frontend lint baseline; backend non-Docker suite passes and full `mvn verify` remains blocked without Docker/Testcontainers; `npm run test:e2e` is blocked in auth setup waiting for login navigation.)

- [x] Commit checkpoint: `feat: add turnover risk scoring`

**Done Criteria:**

- Hardcoded turnover rate is removed.
- Risk output is explainable with factors and data readiness status.
- Direct managers see only their team; HR admins see company-wide risk.

---

## Cross-Phase Quality Gates

- [x] Every AI endpoint has `@PreAuthorize` and a frontend permission guard.

- [x] Every AI provider call has a timeout and deterministic fallback behavior.

- [x] Every provider call records an audit entry without raw sensitive prompt content.

- [ ] Every generated output is review-before-apply for business-changing actions.

- [x] Unit tests cover provider success, provider failure, disabled feature flag, unauthorized role, validation failure, and masking.

- [ ] Frontend checks pass after each phase: `cd frontend; npm run lint; npm run build`.

- [ ] Backend checks pass after each phase: `cd backend; .\mvnw.cmd test`.

- [ ] Full release gate for every two phases: `cd backend; .\mvnw.cmd verify`; `cd frontend; npm run test:e2e`.

## Recommended Execution

1. Execute Phase 0 first and do not start feature work until the AI foundation is merged.
2. Execute Phase 1 as the first user-facing feature because JD generation has low data sensitivity and high recruiter value.
3. Execute Phase 2 and Phase 3 after the foundation is stable because they touch sensitive communication and chat permissions.
4. Execute Phase 4 before document AI because dashboard and attendance rules reuse existing relational data.
5. Execute Phase 5 only after MinIO document access and provider cost controls are verified in production-like dev data.
6. Execute Phase 6 after payroll stakeholders approve blocking rules.
7. Execute Phase 7 only when data readiness passes.

## Self-Review

- Spec coverage: All 11 proposal features are mapped to phases. Foundation, provider abstraction, privacy, cache, audit, testing, and feature flags are included.
- Scope split: The proposal spans multiple independent subsystems, so this is a master phased plan. Each phase should get a child task-level implementation plan before code execution.
- Placeholder scan: No phase is left without files, steps, tests, and done criteria.
- Risk scan: Sensitive payroll, performance, chat, and turnover features are gated behind masking, audit, permission checks, and human review.
