FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/paylink-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
