# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM builder AS select
ARG MODULE
RUN \
    if [ "$MODULE" = "lambdas/event-normalizer" ]; then \
      cp "$MODULE"/target/*-shaded.jar /tmp/app.jar; \
    else \
      cp "$MODULE"/target/*.jar /tmp/app.jar; \
    fi

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
RUN addgroup -S habitloop && adduser -S -G habitloop habitloop
COPY --from=select /tmp/app.jar /app/app.jar
USER habitloop
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
