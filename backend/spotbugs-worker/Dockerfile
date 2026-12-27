FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=/spotbugs
FROM eclipse-temurin:21-jdk
COPY --from=build /spotbugs /opt/spotbugs
COPY scan.sh /opt/scan.sh
USER 65534:65534
ENTRYPOINT ["/bin/sh", "/opt/scan.sh"]
