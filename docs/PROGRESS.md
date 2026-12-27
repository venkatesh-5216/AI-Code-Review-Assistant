# Development progress

## Day 1

- Inspected the existing application and health controller. The original properties only set the application name.
- Selected stable Spring Boot 4.2.0 and kept the Java 21 target. The installed JDK is 26.0.2.1.
- Added a database-free bootstrap profile and a React/TypeScript/Vite starter.
- Initialized Git locally and later published the private repository under `venkatesh-5216/AI-Code-Review-Assistant`.
- Verified that Spring Boot starts on JDK 26.0.2.1 and compiles for Java 21. A live HTTP request to `GET /api/health` returned 200 with status UP.
- Removed the duplicate root `src` tree after confirming it contained only empty folders. The backend packages are under `backend/src/main/java`.

## Day 2

- Applied Flyway migration V1 to an isolated PostgreSQL 17.10 instance. Verified a second startup validated the existing migration.
- Verified registration, BCrypt hashes, login, JWT-protected routes, profile update, logout, and one-time password reset with session revocation.
- Password reset email was captured by a test mail sender. Delivery through a real SMTP provider remains unverified.

## Day 3

- Added the landing page, authentication forms, protected dashboard, review submission and results pages, and profile page.
- The React frontend uses the real API and supports light and dark themes. The production build passed.
- A headless Edge smoke test verified protected routing, registration, login, editing Java in Monaco, displaying real Checkstyle findings, single-file upload, profile update, mobile layout, theme switching, and logout.

## Day 4

- Added pasted Java, multipart Java and ZIP submission with UTF-8 validation and bounded archive processing.
- The PostgreSQL workflow test accepted multiple Java files, ignored unsupported ZIP entries and dependency/build folders, and rejected a ZIP entry with a parent path segment.

## Day 5

- Added Checkstyle rules and persisted findings with severity, original file path, line, explanation and suggestion.
- The PostgreSQL workflow test found `AvoidStarImport` at the expected line, accepted clean Java without findings, and denied read access to another user's report.
- The Maven integration suite passed with 2 tests, 0 failures, 0 errors and 0 skipped.

## Days 6–7

- Added PMD, its duplicate-code detector, and optional isolated SpotBugs. Analyzer labels are stored with each finding.
- Added JavaParser metrics for declarations, cyclomatic complexity, nonblank lines, average method length and maintainability. Reports show parsing coverage and analyzer availability.
- Ran the SpotBugs CLI on the checked-in null-dereference fixture. It identified `NP_ALWAYS_NULL`. Docker is unavailable on this workstation, so the isolated worker still needs a runtime test.

## Days 8–10

- Added opt-in OpenAI review, validated AI findings and AI documentation in the report.
- Added local class, method and API reference generation for submissions without AI enabled.
- Mock HTTP tests covered AI opt-in and response validation. Live OpenAI and SMTP checks require configured accounts.

## Days 11–13

- Added paginated project-name search, upload-type filters and owner-only review deletion.
- Added analyzer filters, a metrics grid, AI and SpotBugs status, and a generated documentation section.
- The Maven suite passed all four tests, including the PostgreSQL 17 workflow with both Flyway migrations, PMD findings, metrics, stored documentation, history filtering and owner-only deletion.
- The production React build and Spring Boot package passed. Headless Edge verified direct routing, registration, login, Monaco submission, findings, metrics, documentation, filtered history and confirmed deletion. The live review API also detected repeated Java statements with PMD CPD.

## Day 14

- Added a same-origin deployment Dockerfile and a deployment and demo guide.
- The source repository is published on GitHub. Added a Render preview Blueprint and a 5:12 captioned local demo using the packaged app and a disposable PostgreSQL database. The live deployment URL remains pending.
- The [internship checklist](INTERNSHIP_CHECKLIST.md) maps the reference tabs to local features and submission steps.

## Project review follow-up

- Stream skipped ZIP entries through a fixed-size buffer while still counting their expanded bytes against the upload limit.
- Added regression tests for upload limits, invalid UTF-8, missing AI credentials and provider timeouts.
- Added an OpenAPI contract, a setup and architecture guide in the README, and a GitHub Actions workflow for the frontend, PostgreSQL workflow and isolated SpotBugs worker.
- Maven verification passed locally with nine tests successful and two Docker worker tests skipped. Docker was unavailable locally. The PostgreSQL workflow ran against an isolated PostgreSQL 17 instance.
- [GitHub Actions](https://github.com/venkatesh-5216/AI-Code-Review-Assistant/actions/runs/52139258712) passed both Linux jobs, including the two isolated SpotBugs worker scenarios, the PostgreSQL workflow and the React production build.
