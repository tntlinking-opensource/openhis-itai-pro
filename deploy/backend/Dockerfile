# syntax=docker/dockerfile:1
# OpenHIS 后端镜像：在容器内从源码构建 health-app 可执行 JAR
# 构建上下文（context）必须是仓库根目录 /workspace，而不是本文件所在目录

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src

# 只复制后端多模块工程，避免把前端/无关文件带入构建上下文
COPY openhis-health-opensource/ ./

# Whale Framework 只提供预编译二进制，位于 dist/framework-maven-repo。
# 缺少 JAR 时直接失败并给出明确提示（只有 .pom 占位文件同样视为缺失）。
RUN set -e; \
    jar_count=$(find dist/framework-maven-repo -name '*.jar' | wc -l); \
    if [ "$jar_count" -eq 0 ]; then \
      echo "=================================================================="; \
      echo "ERROR: dist/framework-maven-repo 中缺少 Whale Framework 预编译 JAR。"; \
      echo "请下载 framework-maven-repo-<版本>.zip，解压到"; \
      echo "  openhis-health-opensource/dist/framework-maven-repo/"; \
      echo "或改用预构建 JAR 方式（deploy/backend/Dockerfile.prebuilt）。"; \
      echo "=================================================================="; \
      exit 1; \
    fi; \
    echo "found $jar_count framework jars"

# 依赖缓存：重复构建无需重新下载 Maven 依赖
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B clean package -Popensource,binary-framework -pl whale-health/health-app -am -DskipTests

FROM eclipse-temurin:17-jre-jammy AS runtime

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms512m -Xmx2g -XX:MaxRAMPercentage=75"

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl tzdata \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
RUN mkdir -p /app/logs

COPY --from=build /src/whale-health/health-app/target/health-app-*.jar /app/app.jar

EXPOSE 8081

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -jar /app/app.jar"]
