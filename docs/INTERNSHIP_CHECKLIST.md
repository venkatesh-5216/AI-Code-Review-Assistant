# Internship requirements and submission checklist

Reviewed the five linked tabs of the [Java AI Code Review Assistant assignment](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit).

| Reference tab | What it means for this project |
| --- | --- |
| [Core Features](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit?tab=t.r7wytiqybgba) | Registration, login, logout, reset, profile, Java submissions, three static analyzers, AI findings, complexity metrics, generated documentation and searchable, deletable review history. PDF, HTML and Markdown exports are optional. |
| [Suggested Tech Stack](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit?tab=t.95arye3qrbo5) | The project uses React, Tailwind, Spring Boot, Maven, PostgreSQL, Hibernate, JWT and MultipartFile. The four required business tables are in the SQL schema. |
| [Two-Week Schedule](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit?tab=t.dc8g3r8mjl3q) | Days 1–5 establish submission and Checkstyle. Days 6–11 add analyzers, results, AI, documentation and history. Days 12–14 focus on verification, UI and public submission. |
| [Learning Outcomes and Deliverables](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit?tab=t.iq95684ztv78) | Submit source, GitHub URL, database schema, API documentation, README, live URL, demo video and sample tests. Bonus items are optional. |
| [Resource List](https://docs.google.com/document/d/1NgsAmi2gwjkeZhlC1heQDlfkdHZxUcPWicHdKjngH88/edit?tab=t.3twc6rk6dcyj) | Use the documentation and tutorials as implementation references. The assignment suggests a Java review prompt and structured JSON. Chart.js and PDF libraries are resources for presentation and optional exports. |

## What to prepare for submission

| Assignment checklist | Implementation or verification |
| --- | --- |
| Registration, login, logout, reset, profile | Email/password flow and profile are implemented. Reset email requires SMTP. |
| Source processing and analysis | Paste, files, ZIP, and public GitHub imports. Checkstyle, PMD, isolated SpotBugs, JavaParser, and defensive security findings. SpotBugs requires its Docker worker. |
| AI analysis and documentation | Opt-in AI findings, documentation, refactoring recommendations, and unit test suggestions. Live calls require an OpenAI API key. |
| Complexity, history, and reports | Java complexity metrics, searchable and deletable history, before-and-after comparison, severity counts, quality score, PDF, HTML, Markdown, and README summary. |
| Multilingual and editor bonuses | Java, Python, and JavaScript, with Monaco and light and dark themes. |
| Repository analytics and email | Per-repository totals and scores for new GitHub imports. Review email requires SMTP. |
| Collaboration and administration | Private workspaces, one-time invitations, read-only report sharing, and an admin-only aggregate dashboard. |
| Docker and CI | Dockerfile, separate worker image, and GitHub Actions verification. |
| Deliverables | Source, GitHub repository, database schema, API documentation, README, sample cases, and a 5:30 Java demo are in the repository. A public live URL and a walkthrough of the latest features are pending. |

The review page supports HTML and Markdown downloads and browser Save as PDF. The project also implements the multilingual bonus with Java, Python, and JavaScript, including mixed-language ZIP submissions and analyzer labels in reports. Java complexity metrics apply to Java files only.

1. Run the app with PostgreSQL and verify SMTP password reset and an opted-in OpenAI review with your environment settings.
2. Verify SpotBugs with the isolated Docker worker. Use the null-dereference sample and check that the report labels its result as SpotBugs.
3. Publish to the approved GitHub repository and deploy on a host that can also run the SpotBugs worker. Verify the live URL.
4. Include the mixed-language review and report exports in the 5–10 minute walkthrough. Submit the video link alongside the repository URL, deployed URL, and sample results.

See the [deployment and demo guide](DEPLOYMENT.md) and the [implementation and verification log](PROGRESS.md).
