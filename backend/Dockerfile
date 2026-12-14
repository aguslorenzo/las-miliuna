# Stage 1: Build Spring Boot executable JAR with Gradle Wrapper
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /workspace

# Copy Gradle wrapper and build metadata first to maximize Docker layer caching
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle

RUN sed -i 's/\r$//' gradlew \
    && chmod +x gradlew \
    && ./gradlew dependencies --no-daemon

# Copy application sources and assemble fat JAR
COPY src ./src

RUN ./gradlew bootJar --no-daemon -x test \
    && rm -f build/libs/*-plain.jar \
    && cp build/libs/*.jar /workspace/app.jar

# Stage 2: Minimal JRE Alpine runtime with non-root user
FROM eclipse-temurin:21-jre-alpine AS runtime

WORKDIR /app

RUN addgroup -S appgroup \
    && adduser -S appuser -G appgroup

COPY --from=builder --chown=appuser:appgroup /workspace/app.jar /app/app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
