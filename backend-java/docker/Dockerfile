# syntax=docker/dockerfile:1

FROM --platform=linux/amd64 gradle:8.14.3-jdk21 AS build
WORKDIR /workspace

COPY build.gradle.kts settings.gradle.kts gradle.properties ./
COPY src ./src
RUN --mount=type=cache,target=/home/gradle/.gradle gradle bootJar --no-daemon

FROM --platform=linux/amd64 gradle:8.14.3-jdk21
WORKDIR /app

# Local TTS fallback used when LemonFox is not configured.
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends espeak-ng \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build --chown=gradle:gradle /workspace/build/libs/*.jar /app/app.jar

USER gradle
EXPOSE 8081
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
