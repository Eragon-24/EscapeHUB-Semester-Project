FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY pom.xml .
COPY config ./config
COPY src ./src
COPY .git ./.git
ARG RELEASE_TAG
RUN if [ -n "$RELEASE_TAG" ]; then \
        mvn -B "-Drevision=${RELEASE_TAG#v}" -DskipTests package; \
    else \
        mvn -B -DskipTests package; \
    fi \
    && sh -c 'set -- target/escapehub-*.jar; [ "$#" -eq 1 ] && cp "$1" /workspace/app.jar'

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 10001 spring
COPY --from=build /workspace/app.jar /app/escapehub.jar
USER spring
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/escapehub.jar"]