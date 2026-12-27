# AI Code Review Assistant

AI Code Review Assistant is a Java source review application developed for the Labmentix internship.

## Local development

Use the Maven Wrapper in `backend` and npm in `frontend`. The Java build targets Java 21. The database-free Spring profile is intended for the health endpoint.

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=bootstrap"
```

With the backend running, open http://localhost:8080/api/health.

## Run with PostgreSQL

Create a PostgreSQL database and a dedicated login with privileges to create objects in its schema. Set the environment variables from [.env.example](.env.example) in the backend shell. Confirm the port for your PostgreSQL instance. Generate a random base64 JWT signing key with at least 32 bytes of entropy. Set the SMTP variables and sender address to enable password reset delivery.

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

In a second terminal, run `npm ci` and `npm run dev` from `frontend`, then open http://localhost:5173.

Checkstyle, PMD, source metrics and Java API reference generation run locally. To enable AI review, set `OPENAI_API_KEY` and opt in when submitting. To enable SpotBugs, build the worker Docker image and set `APP_SPOTBUGS_IMAGE`. See the [deployment guide](docs/DEPLOYMENT.md) for the worker setup and demo outline.

For testing, run `.\mvnw.cmd test` in `backend`. To include the PostgreSQL workflow test, point the backend environment variables to a dedicated test database and set `CODELENS_POSTGRES_TEST=true`. Run `npm run build` in `frontend` to type-check and bundle the application.

See [API documentation](docs/API_DOCUMENTATION.md), [architecture](docs/ARCHITECTURE.md), and [development progress](docs/PROGRESS.md).
