# Build context is the repository root (see docker-compose.yml): this module
# aggregates every other backend module, so Maven needs the whole reactor.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Copy every module's pom.xml first (cheap) so Maven's reactor parser can
# resolve the full module graph before any real source is copied in.
COPY pom.xml .
COPY backend/common-lib/pom.xml backend/common-lib/pom.xml
COPY backend/application-service/pom.xml backend/application-service/pom.xml
COPY backend/allocation-service/pom.xml backend/allocation-service/pom.xml
COPY backend/scoring-results-service/pom.xml backend/scoring-results-service/pom.xml
COPY backend/notify-service/pom.xml backend/notify-service/pom.xml
COPY backend/simulators/pom.xml backend/simulators/pom.xml
COPY backend/backend-app/pom.xml backend/backend-app/pom.xml
RUN mvn -q -pl backend/backend-app -am dependency:go-offline

COPY backend/common-lib/src backend/common-lib/src
COPY backend/application-service/src backend/application-service/src
COPY backend/allocation-service/src backend/allocation-service/src
COPY backend/scoring-results-service/src backend/scoring-results-service/src
COPY backend/notify-service/src backend/notify-service/src
COPY backend/simulators/src backend/simulators/src
COPY backend/backend-app/src backend/backend-app/src
RUN mvn -q -pl backend/backend-app -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/backend/backend-app/target/backend-app-*.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
