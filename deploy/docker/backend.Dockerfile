# syntax=docker/dockerfile:1
# 后端生产镜像：Maven 多阶段构建 -> 精简 JRE 21 运行镜像（非 root 运行）
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY backend/pom.xml ./pom.xml
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S risk && adduser -S -G risk -h /app risk \
    && mkdir -p /app/logs \
    && chown -R risk:risk /app

COPY --from=build --chown=risk:risk /build/target/risk-core-*.jar /app/app.jar

USER risk
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    LOG_DIR=/app/logs

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -q -O - http://127.0.0.1:8080/api/health | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-XX:+UseG1GC", "-jar", "/app/app.jar"]
