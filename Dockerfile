# Multi-stage Render production build for Grand Azure Spring Boot backend.
# Keeps private .env, local databases, frontend assets, and Maven sources out of the runtime image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY backend/pom.xml backend/pom.xml
# The libraries are a layer of their own, so a change in the code does not download them again.
RUN mvn -B -ntp -q -f backend/pom.xml -DskipTests -Dspring-boot.repackage.skip=true package
COPY backend/src backend/src
RUN mvn -B -ntp -f backend/pom.xml -DskipTests package \
    && java -Djarmode=tools -jar backend/target/grand-azure-backend.jar extract --destination /app/run

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
RUN apk upgrade --no-cache \
    && apk add --no-cache fontconfig ttf-dejavu font-noto-devanagari \
    && addgroup -S appgroup \
    && adduser -S -G appgroup appuser
COPY --from=build /app/run/lib /app/lib
COPY --from=build /app/run/grand-azure-backend.jar /app/

# Starts the server once against an empty throwaway database and writes down the classes it loaded.
# The real server then reads them ready-made instead of working them out on a small CPU at every start.
# The database, its password and the token key exist only while this step runs and are not in the image.
FROM runtime AS training
RUN apk add --no-cache postgresql16 postgresql16-contrib
COPY backend/train.sh /tmp/train.sh
RUN sh /tmp/train.sh

FROM runtime
COPY --from=training /app/classes.jsa /app/classes.jsa
USER appuser
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/classes.jsa", "-XX:TieredStopAtLevel=1", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/grand-azure-backend.jar"]
