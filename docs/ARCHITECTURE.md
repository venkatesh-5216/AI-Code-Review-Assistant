# Architecture

Vite serves the React application and proxies API requests to Spring Boot during development. The frontend holds the bearer token in memory. Reloading the page requires signing in again. Deploy the frontend and API with a same-origin proxy for the default production configuration.

Spring Security verifies signed JWTs and checks that each session still exists in PostgreSQL. BCrypt hashes passwords. Password reset email carries a random one-time token whose digest is stored in PostgreSQL. The reset transaction changes the password and revokes the user's sessions.

Flyway owns schema migrations under `backend/src/main/resources/db/migration`. Hibernate validates the users table. The review repository scopes SQL reads to the authenticated owner and persists each project, review and its findings in one transaction.

The submission service reads Java source as bounded UTF-8 text. ZIP entries are streamed in memory. Checkstyle receives each accepted source in a uniquely named temporary file and the API reports the original relative path. The analysis path treats submissions as text and clears its temporary files. Review reports contain Checkstyle rule findings and suggestions.

PMD analyzes Java text in memory. Its copy/paste detector runs on submissions up to 512,000 characters and reports repeated runs of at least 75 tokens. JavaParser computes counts and documents type and method declarations and existing JavaDoc. The normalized maintainability index uses Halstead token volume, total cyclomatic complexity and nonblank source lines. It treats Java identifiers and literals as operands and other nontrivia tokens as operators. The report records partial parsing coverage and omits the index if any source fails to parse. The optional SpotBugs worker compiles in a networkless, resource-capped container using `javac -proc:none` and runs SpotBugs on the resulting bytecode. Compiling only against the JDK means submissions with unresolved external dependencies can have a compilation status.

With per-submission consent, the AI adapter sends source to the configured OpenAI model and checks returned finding paths, lines and severity. Reports distinguish AI findings from analyzer output. Flyway V2 adds analyzer labels and stored review details while supporting legacy reports.
