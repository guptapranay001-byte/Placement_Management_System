# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

COPY pom.xml ./
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S placetrack && adduser -S placetrack -G placetrack \
    && mkdir -p /app/storage/resumes /app/storage/offer-letters \
    && chown -R placetrack:placetrack /app

COPY --from=build /app/target/placement-management-system-1.0.0.jar /app/app.jar

USER placetrack

ENV SPRING_PROFILES_ACTIVE=prod \
    JPA_DDL_AUTO=validate \
    RESUME_STORAGE_DIR=/app/storage/resumes \
    OFFER_LETTER_STORAGE_DIR=/app/storage/offer-letters

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
