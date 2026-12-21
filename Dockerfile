# Build stage: compile and package the Spring Boot JAR using Java 21 + Maven
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy Maven descriptor first so dependency layer is cached across builds
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Copy source and build production JAR (skip tests here; run them in CI before deploy)
COPY src ./src
RUN mvn -B clean package -DskipTests

# Runtime stage: lightweight JRE 21 image running as non-root user
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

COPY --from=build /app/target/*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV PORT=8080
EXPOSE 8080

# Render injects PORT dynamically at runtime
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
