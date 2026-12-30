# AI Code Review Assistant

AI Code Review Assistant helps students and developers review Java, Python, and JavaScript before submitting an assignment or opening a pull request. Paste a snippet, upload source files, or submit a mixed-language ZIP project to get findings with source locations and suggested fixes.

## Features

- Checkstyle for style rules and PMD for code smells and duplicate code.
- SpotBugs for bytecode findings when the isolated Docker worker is enabled.
- JavaParser complexity metrics, maintainability index, and generated Java reference documentation.
- Python AST and JavaScript parser checks for syntax and common code issues, with generated class and function outlines. Java files in mixed submissions still use the Java analyzers.
- Full review exports in HTML and Markdown, with a print layout for saving as PDF from the browser.
- One-click multilingual sample with a fixed follow-up review. Compare any two saved reviews to see resolved and new findings, severity changes, and Java complexity side by side.
- Public GitHub repository imports and a side-by-side diff for comparing two pasted versions.
- Defensive security checks for common risky source patterns, plus a finding-based quality score on reviews, reports, comparisons, and the dashboard.
- Optional OpenAI review with per-submission consent. Reports identify which analyzer produced each finding.
- JWT sign-in, BCrypt passwords, email password reset, and searchable review history scoped to the signed-in user.
- Downloadable README summaries, AI refactoring and test suggestions, optional review email, per-repository analytics, and read-only team report sharing.

Workspace owners can issue single-use invitations, share their reports, revoke membership, and unshare reports. The admin dashboard shows aggregate counts only. Database operators can grant admin access by setting `users.administrator` for a specific registered user ID. Registration grants no admin privileges.

The quality score starts at 100 and deducts 12 points per error, 5 per warning, and 1 per info finding, with a floor of zero. It reflects the analyzers that ran and is a triage aid. The security checks flag patterns for review, including dynamic code execution, dynamic HTML assignment, and unsafe deserialization.

## Stack and architecture

| Layer | Technology |
| --- | --- |
| Frontend | React 19, TypeScript 5.9, Vite 7, Tailwind CSS 4, Monaco Editor |
| Backend | Java 21, Spring Boot 4.2.1, Maven Wrapper |
| Database | PostgreSQL 17, Flyway |
| Analysis | Checkstyle 10.26.1, PMD 7.28.0, SpotBugs 4.10.5, JavaParser 3.27.1 |

```mermaid
flowchart LR
    UI[React and Monaco] --> API[Spring Boot API]
    API --> DB[(PostgreSQL)]
    API --> LOCAL[Checkstyle, PMD and JavaParser]
    API --> WORKER[Isolated SpotBugs worker]
    API --> AI[OpenAI when opted in]
```

## Local development

Install a Java 21 JDK, Node.js 22.12 or later, and PostgreSQL 17. Use the included Maven Wrapper. For Python review, install Python 3 and make `python` available on Windows or `python3` on Linux/macOS. The backend uses the TypeScript parser from the frontend's `npm ci` installation for JavaScript review. To use custom locations, set `CODELENS_PYTHON`, `CODELENS_NODE`, or `CODELENS_TYPESCRIPT` in the backend terminal.

To verify Spring Boot without configuring PostgreSQL, start the health-only profile.

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=bootstrap"
```

With the backend running, open http://localhost:8081/api/health.

To create an account or submit a review, use the PostgreSQL setup below. The bootstrap profile serves only the health check. Spring Boot listens on port 8081 locally, and Vite forwards API requests there. If you choose a different backend port, set `PORT` in the backend shell and `CODELENS_PROXY_TARGET` in the frontend shell to match.

## Run with PostgreSQL

Create a PostgreSQL database and a dedicated login with privileges to create objects in its schema. Flyway applies the migrations on startup. Set the variables from [.env.example](.env.example) in the backend shell. Spring Boot reads the shell environment, so copying the example file alone does not load it. Set the actual PostgreSQL port and use a fresh random JWT signing key.

For a new local database, connect with `psql -U postgres -d postgres` and run these commands. The second line prompts for the database password.

```sql
CREATE ROLE codelens LOGIN;
\password codelens
CREATE DATABASE codelens OWNER codelens;
```

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/codelens'
$env:SPRING_DATASOURCE_USERNAME = 'codelens'
$env:SPRING_DATASOURCE_PASSWORD = Read-Host 'PostgreSQL password' -MaskInput
$bytes = [byte[]]::new(32)
[Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
$env:APP_JWT_SECRET = [Convert]::ToBase64String($bytes)
cd backend
.\mvnw.cmd spring-boot:run
```

The example uses PowerShell 7. In a second terminal, run `cd frontend`, `npm ci`, then `npm run dev` and open http://localhost:5173.

Set `OPENAI_API_KEY` for opt-in AI review. Set SMTP variables and a sender address for password reset delivery. To enable bytecode analysis, build the worker image and set `APP_SPOTBUGS_IMAGE` as described in the [deployment guide](docs/DEPLOYMENT.md).

The **New review** page shows when a worker image or OpenAI key is missing. The flags confirm that settings are present. A successful scan or AI response confirms runtime connectivity.

## API and testing

- The [CodeRabbit IDE guide](https://docs.coderabbit.ai/ide) informed the workflow for running a review, inspecting individual findings, and verifying fixes. The [assignment checklist](docs/INTERNSHIP_CHECKLIST.md) maps this project to its internship requirements.
- Import the [OpenAPI contract](docs/openapi.json) into Swagger Editor or Postman. See the [API guide](docs/API_DOCUMENTATION.md) for endpoint behavior and upload limits.
- Run `.\mvnw.cmd verify` from `backend`. To run the HTTP workflow, set `CODELENS_POSTGRES_TEST=true` and use a dedicated test database. To run the worker tests, set `CODELENS_TEST_SPOTBUGS_IMAGE` to a locally built worker image.
- Run `npm ci` and `npm run build` from `frontend` for type checking and bundling. The [GitHub verification run](https://github.com/venkatesh-5216/AI-Code-Review-Assistant/actions/runs/52139258712) passed the frontend build, PostgreSQL workflow, and both isolated SpotBugs worker tests.
- See the [sample inputs and observed findings](sample-tests/README.md) and [development progress](docs/PROGRESS.md).
- Try the Python and JavaScript samples alongside `Dirty.java` in one review. The report labels each analyzer, scopes complexity metrics to Java, and lets you save the complete report in PDF, HTML, or Markdown.

## Security and limitations

Uploads are bounded by file size, expanded ZIP size, and entry count. The SpotBugs worker receives source over standard input and unpacks it into container memory. It runs with a read-only root filesystem, resource limits, no network, and disabled Java annotation processing. It compiles against the JDK alone, so projects that need external dependencies may be skipped at bytecode analysis. Source reaches OpenAI only when the user selects AI review and a key is configured. Reports may contain sensitive code descriptions, so share them only with the intended audience.

## Deployment and demo

The root Dockerfile packages the frontend with Spring Boot for same-origin hosting. The [Render Blueprint](render.yaml) provides a preview configuration using this GitHub repository. The [deployment and demo guide](docs/DEPLOYMENT.md) covers the worker, hosting configuration and presentation. A hosted URL remains pending.

Watch the [5:30 captioned local walkthrough](docs/demo.mp4) for registration, Java submission, reports, documentation, and review history. The walkthrough uses a disposable database and ends with a setup note covering PostgreSQL, the bootstrap profile, and port conflicts.

## Two-week internship schedule

| Day | Labmentix task | Implementation and evidence |
| --- | --- | --- |
| 1 | Plan the project and set up Spring Boot | Organized the repository, kept the Java 21 build target, upgraded to Spring Boot 4.2.0, and verified the health endpoint over HTTP. |
| 2 | Integrate PostgreSQL and Spring Security | Verified Flyway migrations, BCrypt, registration, JWT login, profile updates, logout, and reset-token revocation on PostgreSQL 17. Password reset was tested with a mock mail sender. |
| 3 | Build the dashboard and routing | Built React pages for authentication, the dashboard, submissions, results, and profile. Edge verified protected routing and the main workflow. |
| 4 | Build MultipartFile upload APIs | Verified single and multiple Java files, ZIP archives, and pasted Java. Tests cover UTF-8, file limits, invalid paths, and expanded archive limits. |
| 5 | Integrate Checkstyle | Verified real style findings and saved their source paths, line numbers, severities, and suggestions. |
| 6 | Integrate PMD and SpotBugs | Verified PMD and duplicate detection through the API. GitHub Actions verified that the isolated SpotBugs worker reports the expected null dereference and returns a compilation failure for invalid Java. |
| 7 | Show static analysis reports | Verified saved findings, analyzer labels, severity summaries, and JavaParser complexity metrics. |
| 8 | Integrate OpenAI | Implemented opt-in review and validated response parsing, missing-key behavior, and provider timeouts. Live provider verification requires an API key. |
| 9 | Build the AI review dashboard | Added AI summaries, findings and status to saved reports. Displaying findings from a live provider response remains part of deployment verification. |
| 10 | Generate documentation | Verified generated class, method and Java API reference content in the saved report and browser. |
| 11 | Add review history and search | Tested pagination, project-name search, upload-type filters, and owner-only review deletion. |
| 12 | Test and debug | GitHub Actions passed both jobs using Java 21, PostgreSQL 17 and Docker. The local packaged-app smoke test passed in Edge. |
| 13 | Improve the interface and performance | Added responsive layouts, light and dark themes, real severity charts, loading states, and on-demand Monaco loading. |
| 14 | Deploy and present | Published the private GitHub repository, prepared the Render preview configuration, and recorded a local walkthrough with updated setup guidance. A verified hosted URL remains pending. |

The [internship checklist](docs/INTERNSHIP_CHECKLIST.md) maps these tasks and submission requirements to the original assignment. The [sample results](sample-tests/README.md) show observed analyzer output.
