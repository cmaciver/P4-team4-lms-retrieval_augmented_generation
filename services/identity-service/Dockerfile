# Stage 1: build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Cache dependencies first
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Build
COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: runtime

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl && adduser -D app

WORKDIR /app

COPY --from=build /app/target/identity-service-0.0.1-SNAPSHOT.jar app.jar

# TODO double check this port number
EXPOSE 8081

USER app
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s CMD curl -fs http://localhost:8081/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]