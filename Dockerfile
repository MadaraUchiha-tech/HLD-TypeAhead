# Stage 1: Build the application
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app

# Copy Gradle wrapper and build scripts
COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./

# Give execution permission to gradlew
RUN chmod +x gradlew

# Download dependencies (this layer is cached)
RUN ./gradlew dependencies --no-daemon

# Copy source code
COPY src src

# Build the executable jar
RUN ./gradlew bootJar --no-daemon

# Stage 2: Create the minimal runtime image
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Copy the built JAR from the builder stage
COPY --from=builder /app/build/libs/*.jar app.jar

# Copy the dataset file
COPY dataset.csv ./

# Expose the application port
EXPOSE 8080

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]
