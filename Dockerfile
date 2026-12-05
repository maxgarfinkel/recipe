FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app

# Download dependencies separately for layer caching
COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle gradle.lockfile ./
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src src
RUN ./gradlew bootJar -x test --no-daemon

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
