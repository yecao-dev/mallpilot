# API. Build from the repo root: docker build -f deploy/api.Dockerfile -t mallpilot-api .
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -q -B -pl mallpilot-api -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/mallpilot-api/target/mallpilot-api-*.jar app.jar
# The CSV map data is read from data/bellevue, relative to the working directory.
COPY --from=build /src/data ./data
# Fixed heap: on a big shared host the JVM would otherwise size itself to the host's memory, which is billed.
ENV JAVA_TOOL_OPTIONS="-Xmx256m -XX:+UseSerialGC"
RUN useradd --system app
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
