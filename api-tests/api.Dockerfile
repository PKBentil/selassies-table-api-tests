# The API that the suite tests, built from this repository's code as it is. The app itself doesn't change.
FROM maven:3.9.16-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# The app has its own unit tests. Here we only need the finished program.
RUN mvn -B -q package -Dmaven.test.skip=true

FROM eclipse-temurin:21.0.13_9-jre-alpine
COPY --from=build /app/target/tables-api-*.jar /app.jar
USER nobody
CMD ["java", "-jar", "/app.jar"]
