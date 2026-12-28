FROM node:22-bookworm-slim AS frontend
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=frontend /app/dist ./src/main/resources/static
RUN mvn -B package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends nodejs python3 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=backend /app/target/backend-*.jar /app/codelens.jar
COPY --from=frontend /app/node_modules/typescript /app/parsers/typescript
USER 65534:65534
ENV PORT=8080
ENV CODELENS_TYPESCRIPT=/app/parsers/typescript
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/codelens.jar"]
