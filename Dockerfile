# ---------- Stage 1: build ----------
# Use a JDK + sbt image only for the build. The final runtime image stays slim.
FROM sbtscala/scala-sbt:eclipse-temurin-21.0.4_7_1.10.7_2.13.14 AS build

WORKDIR /workspace

# Cache sbt deps: copy only build definition first, then resolve.
COPY project/build.properties project/plugins.sbt project/
COPY build.sbt ./
RUN sbt -batch update

# Now copy sources and produce a runnable stage dir at target/universal/stage/.
COPY src ./src
RUN sbt -batch "set Test / test := {}" stage

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:21.0.4_7-jre-jammy AS runtime

# Run as non-root.
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --home-dir /app --shell /sbin/nologin app

WORKDIR /app

# Copy the staged distribution from the build stage.
COPY --from=build --chown=app:app /workspace/target/universal/stage/ /app/

USER app

# Default config can be overridden by env vars at runtime (see README).
ENV APP_HTTP_HOST=0.0.0.0 \
    APP_HTTP_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:+ExitOnOutOfMemoryError -XX:MaxRAMPercentage=75.0"

EXPOSE 8080

# Healthcheck targets the unauthenticated /live endpoint; /ready is preferred for
# orchestrators that distinguish liveness vs. readiness (k8s does this natively
# via probes, see k8s/deployment.yaml).
HEALTHCHECK --interval=30s --timeout=3s --start-period=20s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/live >/dev/null 2>&1 || exit 1

ENTRYPOINT ["/app/bin/scala-ascend"]
