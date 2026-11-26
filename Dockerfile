# syntax=docker/dockerfile:1

# Build the application with Maven dependencies cached across builds.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 chmod +x mvnw \
    && ./mvnw -B dependency:go-offline

COPY src/ src/
COPY config/ config/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B package -DskipTests

# Keep the runtime image free of the JDK, Maven, and source code.
FROM eclipse-temurin:25-jre AS runtime

RUN apt-get -o Acquire::Retries=5 update \
    && apt-get -o Acquire::Retries=5 install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build --chown=10001:10001 /app/target/*.jar /app/app.jar
COPY --from=build --chown=10001:10001 /app/config/ /app/config/

USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]