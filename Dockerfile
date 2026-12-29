# --- Stage 1: Build the Spring Boot JAR with Maven + Java 25 JDK ---
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app

# Copy pom.xml first so Docker caches Maven libraries between builds
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build the executable Spring Boot JAR
COPY src src
RUN mvn package -DskipTests -B

# --- Stage 2: Slim Java 25 JRE runtime image ---
FROM eclipse-temurin:25-jre
WORKDIR /app

# Create a non-root user (security best practice for containers)
RUN useradd --system --create-home appuser

# Copy ONLY the finished JAR from Stage 1 (leaves Maven & JDK behind!)
COPY --from=build --chown=appuser:appuser /app/target/*.jar app.jar

USER appuser

# Document that Spring Boot listens on port 8080
EXPOSE 8080

# Cap JVM heap to 75% of container RAM and use C1-only JIT compilation to cut Cloud Run cold-start time
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:TieredStopAtLevel=1", "-jar", "/app/app.jar"]