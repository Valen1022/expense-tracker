# Build stage: compile and package the jar.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# The first call downloads Maven and the dependencies. Maven Central sometimes answers 429 (too many
# requests), so try again a few times, waiting longer each time.
RUN chmod +x mvnw && \
    for attempt in 1 2 3 4; do \
      ./mvnw -B -q dependency:go-offline && exit 0; \
      echo "Maven download failed (attempt $attempt), waiting"; \
      sleep $((attempt * 15)); \
    done; \
    exit 1
COPY src src
RUN ./mvnw -B -q -DskipTests package

# Run stage: only the JRE and the jar, as a non-root user.
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]
