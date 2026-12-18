# Multi-stage Render production build for Grand Azure Spring Boot backend.
# Keeps private .env, local databases, frontend assets, and Maven sources out of the runtime image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
RUN mvn -B -ntp -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache fontconfig ttf-dejavu \
    && addgroup -S appgroup \
    && adduser -S -G appgroup appuser
COPY --from=build /app/backend/target/grand-azure-backend.jar /app/grand-azure-backend.jar
RUN chown appuser:appgroup /app/grand-azure-backend.jar
USER appuser
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/grand-azure-backend.jar"]
