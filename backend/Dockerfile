# syntax=docker/dockerfile:1

# ---- build ---------------------------------------------------------------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Camada de dependências: só é refeita quando pom.xml/mvnw mudam.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && chmod +x mvnw \
    && sed -i 's/\r$//' mvnw

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -DskipTests package

# ---- runtime -------------------------------------------------------------
FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --create-home app

WORKDIR /app
COPY --from=build --chown=app:app /workspace/target/*.jar app.jar

# Config vem 100% por variáveis de ambiente (12-factor):
# DB_URL, DB_USER, DB_PASSWORD, PROCOACH_JWT_SECRET, PORT.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

# Probe de prontidão do Spring Boot Actuator (DB incluso no grupo readiness).
# O curl é instalado na imagem de runtime; -f faz o healthcheck falhar em 5xx.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1

USER app
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
