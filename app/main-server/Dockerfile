FROM gradle:9.2.1-jdk21 AS builder

WORKDIR /app

COPY build.gradle.kts settings.gradle.kts ./

RUN gradle dependencies --no-daemon

COPY src ./src

RUN gradle clean bootJar --no-daemon

RUN mkdir /app/tmp


FROM eclipse-temurin:25-alpine-3.23

WORKDIR /app

RUN apk add --no-cache curl

COPY --from=builder /app/build/libs/*.jar app.jar
COPY --from=builder --chmod=755 --chown=nonroot /app/tmp /app/tmp

ENV JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=/app/tmp"

EXPOSE 8080

ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]