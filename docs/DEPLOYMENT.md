# Deployment and presentation

## Deploy the application

1. Provision PostgreSQL and create a dedicated database login. Set the connection variables from the root environment example in the hosting dashboard.
2. Build the root Dockerfile or create a Docker web service using it. The image serves React and the API from one origin. Configure `/api/health` as the health check.
3. Set `APP_JWT_SECRET` to a base64 value generated from at least 32 cryptographically random bytes. Set `APP_FRONTEND_URL` to the public origin and configure SMTP for password reset.
4. Set `OPENAI_API_KEY` to enable opt-in AI reviews. Keep the key in the backend environment. Submit a sample with the opt-in checked and verify the generated findings and documentation.
5. For isolated SpotBugs, build the separate worker image on a trusted Docker host with `docker build -t codelens-spotbugs:local backend/spotbugs-worker`. Run the backend directly on that host with `APP_SPOTBUGS_IMAGE=codelens-spotbugs:local`. The packaged web image does not include a Docker client or require a Docker socket. On hosts without the worker runtime, reports display SpotBugs as unavailable. Choose a host with the worker runtime before submitting a deployment that demonstrates all analyzers.
6. Verify registration, password reset email, review submission, complete analyzer status, history, and deletion at the actual deployment URL.

## Record the 5–10 minute demo

- 0:00–1:00 — State the problem and show the React, Spring Boot, PostgreSQL and analysis flow.
- 1:00–2:00 — Register, sign in and open the dashboard.
- 2:00–4:00 — Submit Java and show Checkstyle, PMD, SpotBugs and complexity metrics.
- 4:00–5:30 — Opt in to AI review and show suggestions and source documentation.
- 5:30–6:30 — Search and filter history, open a saved report and delete a test review.
- 6:30–7:30 — Show the repository, deployment URL and sample test results.

## Submission checklist

- Frontend and backend source
- Approved and published GitHub repository URL
- PostgreSQL schema and Flyway migrations
- API documentation and README
- Live deployment URL
- Recorded demo video
- Sample test cases and observed results
