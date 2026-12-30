# API documentation

The [OpenAPI 3.1 contract](openapi.json) can be imported into Swagger Editor or Postman.

All paths start with `/api`. Send JSON with `Content-Type: application/json` except for multipart uploads. Protected endpoints require `Authorization: Bearer <accessToken>`.

| Method and path | Body | Success |
| --- | --- | --- |
| GET /health | | 200 with application name, status and message |
| POST /auth/register | `name`, `email`, `password`, optional `confirmPassword` | 201 with profile |
| POST /auth/login | `email`, `password` | 200 with `accessToken` and `user` |
| POST /auth/logout | | 204 |
| POST /auth/forgot-password | `email` | 202 when email delivery is configured |
| POST /auth/reset-password | `token`, `password`, optional `confirmPassword` | 204 |
| GET /auth/profile | | 200 with profile |
| PATCH /auth/profile | `name` | 200 with updated profile |
| GET /reviews | Query `q`, `type` (PASTE, FILES, ZIP, or GITHUB), and zero-based `page` | 200 with up to 50 matching summaries |
| GET /reviews/{id} | | 200 with review summary and findings |
| GET /reviews/analyzers | | 200 with `spotBugsConfigured` and `openAiConfigured` booleans, with no credentials or runtime details |
| DELETE /reviews/{id} | | 204 and removal of the review and its findings |
| POST /reviews/paste | `projectName`, `fileName`, `code`, optional boolean `aiReview` | 201 with review summary and findings |
| POST /reviews | Multipart `projectName`, one or more `files` fields and optional boolean `aiReview` | 201 with review summary and findings |
| POST /reviews/github | `projectName`, `repository` (public URL or `owner/repo`), optional boolean `aiReview` | 201 with review of the default branch |
| POST /reviews/compare | `projectName`, `fileName`, `before`, `after` | 201 with `beforeId` and `afterId` |
| POST /reviews/{id}/email | | 204 after emailing the signed-in owner a report link |
| GET /repository-analytics | | 200 with totals, average scores, and last review dates for imported repositories |
| GET /workspaces | | 200 with owned and joined workspaces |
| POST /workspaces | `name` | 201 with workspace |
| POST /workspaces/{id}/invites | | 200 with single-use invite code, owner only |
| POST /workspaces/join/{code} | | 200 with joined workspace ID |
| GET /workspaces/{id}/members | | 200 with members, owner only |
| DELETE /workspaces/{id}/members/{member} | | 204 when the owner removes a member or a member leaves |
| GET /workspaces/{id}/reviews | | 200 with shared review summaries available to the member |
| GET /workspaces/{id}/reviews/{review} | | 200 with a shared report, members only |
| PUT /workspaces/{id}/reviews/{review} | | 204 when the owner shares an owned review |
| DELETE /workspaces/{id}/reviews/{review} | | 204 when the owner removes a shared review |
| GET /admin/overview | | 200 with aggregate counts, or 403 for users without the administrator role |

A finding contains `analyzer`, `severity`, `issue`, `explanation`, `suggestion`, `fileName` and `lineNumber`. A finding can have a null line number when the analyzer cannot identify one.

When the SpotBugs worker cannot compile the submission, available file-level diagnostics appear as `Java compiler` findings. A SpotBugs result requires successful compilation.

Review summaries include `qualityScore`. It starts at 100, deducts 12 per error, 5 per warning, and 1 per info finding, and stops at zero. Compare scores with consistent analyzer settings and source coverage.

Review details include `analysis.metrics`, `aiStatus`, `aiSummary`, `documentation`, and `spotbugsStatus`. Older reports can have null analysis fields. AI review defaults to off, and an opted-in submission may have an unavailable status when the model is unconfigured, the source exceeds 48,000 characters, or the provider fails. SpotBugs reports whether the worker completed, was unavailable, timed out, or could not compile the submission.

Use passwords at least 12 characters long and at most 72 UTF-8 bytes. Access tokens expire after 30 minutes. Reset links expire after 20 minutes, are single-use and revoke active sessions on success.

The web form requires password confirmation for registration and reset. API clients may omit it for backward compatibility. A supplied confirmation must match.

Invalid requests return 400. Missing or invalid authentication returns 401. Review IDs outside the signed-in user's account return 404. Duplicate registration email returns 409. Uploads that exceed server request limits return 413. Password reset delivery returns 503 when SMTP is unconfigured.

Paste and upload support UTF-8 Java (`.java`), Python (`.py`), and JavaScript (`.js`, `.mjs`, `.cjs`). The filename selects the analyzer. Uploads accept up to 100 source files or one ZIP, including mixed-language submissions. The source limit is 256 KiB per file and 8 MiB in aggregate. The ZIP limit is 512 entries and 8 MiB in expanded bytes, including skipped entries. ZIP paths such as `target/`, `build/`, `.venv/`, and `node_modules/` are skipped. Complexity metrics and SpotBugs apply to Java files. A request returns HTTP 503 if a required local analyzer runtime is unavailable.

GitHub imports use the same archive limits. Private repositories can be reviewed by uploading an authorized local ZIP. Code comparison analyzes both versions locally and saves the two reports in a single transaction. Submitted source is used during analysis and the browser previews the diff in memory.
