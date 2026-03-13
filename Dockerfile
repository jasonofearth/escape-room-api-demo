# ---- Build Stage ----
FROM gradle:8.7-jdk17 AS builder

WORKDIR /app

# Copy gradle files first for layer caching
COPY settings.gradle build.gradle ./
RUN gradle dependencies --no-daemon || true

# Copy source and build the fat JAR
COPY src ./src
RUN gradle shadowJar --no-daemon


# ---- Runtime Stage ----
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Create a directory for the SQLite database file
RUN mkdir -p /data

# Copy the fat JAR from the build stage
COPY --from=builder /app/build/libs/*-fat.jar app.jar

EXPOSE 8080

# Mount /data as a volume to persist the SQLite DB across container restarts
VOLUME ["/data"]

ENTRYPOINT ["java", "-jar", "app.jar"]
