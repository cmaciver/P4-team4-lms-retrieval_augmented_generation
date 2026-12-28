FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
# patched base plus curl for healthcheck
RUN apk upgrade --no-cache && apk add --no-cache curl && adduser -D app
USER app
COPY --from=build /app/target/course-catalog-service-*.jar /app.jar
EXPOSE 8082
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s CMD curl -fs http://localhost:8082/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app.jar"]
