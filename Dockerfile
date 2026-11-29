FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
ARG PROFILE=pgvector
RUN mvn -q -P${PROFILE} -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd -r app
USER app
COPY --from=build /src/target/insurance-assistant-0.1.0.jar /app.jar
ENTRYPOINT ["java","-jar","/app.jar"]
