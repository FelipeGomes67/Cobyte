# Build only the Spring Boot API; Ollama and STT run separately.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src/main ./src/main
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app
ENV TZ=America/Sao_Paulo
# Leave room for metaspace, native buffers and threads in the 512 MB instance.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55.0 -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true"
COPY --from=build --chown=10001:10001 /build/target/cobyte-api-0.0.1-SNAPSHOT.jar ./app.jar
USER 10001:10001
EXPOSE 10000
ENTRYPOINT ["sh", "-c", "exec java -jar /app/app.jar --server.address=0.0.0.0 --server.port=${PORT:-10000}"]
