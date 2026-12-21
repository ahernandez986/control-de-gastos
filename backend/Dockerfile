FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
# The Maven wrapper needs unzip to check the download against its SHA-256.
RUN apt-get update && apt-get install -y --no-install-recommends unzip && rm -rf /var/lib/apt/lists/*
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Maven Central sometimes limits shared CI runners (HTTP 429), so the downloads are retried with a wait.
RUN for attempt in 1 2 3 4; do \
      ./mvnw -B -q dependency:go-offline && break; \
      [ "$attempt" = 4 ] && exit 1; \
      echo "Download failed, retrying in $((attempt * 20)) s" >&2; sleep $((attempt * 20)); \
    done
COPY src src
# Tests need Docker, so they run in their own CI job instead of here.
RUN ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
