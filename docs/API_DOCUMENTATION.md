# API documentation

The [OpenAPI 3.1 contract](openapi.json) can be imported into Swagger Editor or Postman.

All paths start with `/api`. Send JSON with `Content-Type: application/json` except for multipart uploads. Protected endpoints require `Authorization: Bearer <accessToken>`.

| Method and path | Body | Success |
| --- | --- | --- |
| GET /health | | 200 with application name, status and message |
| POST /auth/register | `name`, `email`, `password` | 201 with profile |
| POST /auth/login | `email`, `password` | 200 with `accessToken` and `user` |
| POST /auth/logout | | 204 |
| POST /auth/forgot-password | `email` | 202 when email delivery is configured |
| POST /auth/reset-password | `token`, `password` | 204 |
| GET /auth/profile | | 200 with profile |
| PATCH /auth/profile | `name` | 200 with updated profile |
| GET /reviews | Query `q`, `type` (PASTE, FILES or ZIP), and zero-based `page` | 200 with up to 50 matching summaries |
| GET /reviews/{id} | | 200 with review summary and findings |
| DELETE /reviews/{id} | | 204 and removal of the review and its findings |
| POST /reviews/paste | `projectName`, `fileName`, `code`, optional boolean `aiReview` | 201 with review summary and findings |
| POST /reviews | Multipart `projectName`, one or more `files` fields and optional boolean `aiReview` | 201 with review summary and findings |

A finding contains `analyzer`, `severity`, `issue`, `explanation`, `suggestion`, `fileName` and `lineNumber`. A finding can have a null line number when the analyzer cannot identify one.

Review details include `analysis.metrics`, `aiStatus`, `aiSummary`, `documentation`, and `spotbugsStatus`. Older reports can have null analysis fields. AI review defaults to off, and an opted-in submission may have an unavailable status when the model is unconfigured, the source exceeds 48,000 characters, or the provider fails. SpotBugs reports whether the worker completed, was unavailable, timed out, or could not compile the submission.

Use passwords at least 12 characters long and at most 72 UTF-8 bytes. Access tokens expire after 30 minutes. Reset links expire after 20 minutes, are single-use and revoke active sessions on success.

Invalid requests return 400. Missing or invalid authentication returns 401. Review IDs outside the signed-in user's account return 404. Duplicate registration email returns 409. Uploads that exceed server request limits return 413. Password reset delivery returns 503 when SMTP is unconfigured.

Paste and upload support UTF-8 Java (`.java`), Python (`.py`), and JavaScript (`.js`, `.mjs`, `.cjs`). The filename selects the analyzer. Uploads accept up to 100 source files or one ZIP, including mixed-language submissions. The source limit is 256 KiB per file and 8 MiB in aggregate. The ZIP limit is 512 entries and 8 MiB in expanded bytes, including skipped entries. ZIP paths such as `target/`, `build/`, `.venv/`, and `node_modules/` are skipped. Complexity metrics and SpotBugs apply to Java files. A request returns HTTP 503 if a required local analyzer runtime is unavailable.
