# Outbox worker (no HTTP port). Build from the repo root: docker build -f deploy/worker.Dockerfile -t mallpilot-worker .
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -q -B -pl mallpilot-worker -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/mallpilot-worker/target/mallpilot-worker-*.jar app.jar
# Fixed heap: on a big shared host the JVM would otherwise size itself to the host's memory, which is billed.
ENV JAVA_TOOL_OPTIONS="-Xmx256m -XX:+UseSerialGC"
RUN useradd --system app
USER app
ENTRYPOINT ["java", "-jar", "app.jar"]
