# syntax=docker/dockerfile:1
#
# Runtime image. The bootable jar is built and FULLY TESTED by the CI pipeline
# (`./gradlew check`, then `./gradlew bootJar`) before this image is assembled, so the
# image stays minimal and its build needs no network beyond pulling the base image.
#
# Build locally with:
#   ./gradlew bootJar && docker build -t gym-backend .
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Run as an unprivileged user (least privilege; no root in the container).
RUN groupadd --system app && useradd --system --gid app --no-create-home app

# The pre-built Spring Boot jar (built outside the image; see header).
ARG JAR_FILE=build/libs/*.jar
COPY ${JAR_FILE} /app/app.jar
RUN chown -R app:app /app
USER app

EXPOSE 8080

# Container-aware JVM defaults; override JAVA_OPTS at deploy time if needed.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

# Readiness/liveness are served by Spring Boot Actuator at /actuator/health/{readiness,liveness}.
# Configure the platform health check (e.g. App Runner) to hit /actuator/health.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
