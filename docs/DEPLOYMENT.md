# Deployment and presentation

## Deploy the application

The assignment suggests Render or Railway. The repository includes a [Render Blueprint](../render.yaml) for a same-origin preview using a PostgreSQL database you provision separately. In Render, create a Blueprint from `venkatesh-5216/AI-Code-Review-Assistant` and grant Render access to that private repository. Supply the database hostname in JDBC form, such as `jdbc:postgresql://HOST:5432/DBNAME`, and enter the database username and password in Render's secret settings.

The Blueprint uses a free web service for the preview. Render blocks standard outbound SMTP ports on that plan, and the preview image does not run the isolated SpotBugs Docker worker. Use a Docker-enabled host with suitable SMTP connectivity to demonstrate every required feature on a single live URL. See [Render Free service limits](https://render.com/docs/free).

1. Provision PostgreSQL and create a dedicated database login. Set the connection variables from the root environment example in the hosting dashboard.
2. Build the root Dockerfile or create a Docker web service using it. The image serves React and the API from one origin. Configure `/api/health` as the health check.
3. Set `APP_JWT_SECRET` to a base64 value generated from at least 32 cryptographically random bytes. Set `APP_FRONTEND_URL` to the public origin and configure SMTP for password reset.
4. Set `OPENAI_API_KEY` to enable opt-in AI reviews. Keep the key in the backend environment. Submit a sample with the opt-in checked and verify the generated findings and documentation.
5. For isolated SpotBugs, build the separate worker image on a trusted Docker host with `docker build -t codelens-spotbugs:local backend/spotbugs-worker`. Run the backend directly on that host with `APP_SPOTBUGS_IMAGE=codelens-spotbugs:local`. The packaged web image does not include a Docker client or require a Docker socket. On hosts without the worker runtime, reports display SpotBugs as unavailable. Choose a host with the worker runtime before submitting a deployment that demonstrates all analyzers.
6. Verify registration, password reset email, review submission, complete analyzer status, history, and deletion at the actual deployment URL.

## Record the 5–10 minute demo

The [5:30 captioned Java walkthrough](demo.mp4) uses a disposable PostgreSQL database. To demonstrate the current multilingual workflow, upload [Dirty.java](../sample-tests/Dirty.java), [MutableDefault.py](../sample-tests/MutableDefault.py), and [LooseEquality.js](../sample-tests/LooseEquality.js) together. Filter the results by analyzer to show how each language is checked. Correct the Python default argument or JavaScript equality comparison, run the review again, and download the HTML or Markdown report. Use **Save as PDF** to show the print layout.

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
