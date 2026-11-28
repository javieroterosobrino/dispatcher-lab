# syntax=docker/dockerfile:1.7
#
# Self-contained build of the Dispatcher Lab API as a GraalVM native executable.
# The same image runs on AWS Lambda (through the Lambda Web Adapter extension) and on any
# container platform (Cloud Run, a VM, docker run...), where the extension is simply inactive.
#
#   docker build -t dispatcher-lab .
#   docker run -p 8080:8080 dispatcher-lab

# ---- Build: native executable ---------------------------------------------------------------
FROM ghcr.io/graalvm/native-image-community:25-ol9 AS build
WORKDIR /src

# Warm the Maven cache first so this layer is reused until a POM changes. It is best effort
# ("|| true"): the reactor's own dispatcher-core snapshot cannot be resolved before it is built.
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY dispatcher-core/pom.xml dispatcher-core/
COPY dispatcher-api/pom.xml dispatcher-api/
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -Pnative -pl dispatcher-api -am dependency:go-offline -DskipTests || true

COPY dispatcher-core/src dispatcher-core/src
COPY dispatcher-api/src dispatcher-api/src
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -Pnative -pl dispatcher-api -am package -DskipTests

# ---- Runtime: distroless (glibc, no shell) ----------------------------------------------------
# Not the ":nonroot" variant: AWS Lambda runs the container as its own unprivileged user and fails
# with ProcessPermissionDenied when the image pins another one. Everything below is world-readable
# and executable, so the app runs unprivileged on Lambda and with `docker run --user` elsewhere.
FROM gcr.io/distroless/base-debian12

# AWS Lambda Web Adapter: turns Lambda invocations into plain HTTP requests to the app.
COPY --from=public.ecr.aws/awsguru/aws-lambda-adapter:1.1.0 --chmod=0755 /lambda-adapter /opt/extensions/lambda-adapter
COPY --from=build --chmod=0755 /src/dispatcher-api/target/dispatcher-api /app/dispatcher-api
# The native executable links zlib dynamically and distroless/base does not ship it.
# /usr/lib64 is on the LD_LIBRARY_PATH that Lambda forces (it overrides the image's value),
# and the ENV below points plain Docker runs at the same place.
COPY --from=build --chmod=0755 /usr/lib64/libz.so.1 /usr/lib64/libz.so.1

ENV LD_LIBRARY_PATH=/usr/lib64 \
    PORT=8080 \
    AWS_LWA_PORT=8080 \
    AWS_LWA_READINESS_CHECK_PATH=/api/v1/ping
EXPOSE 8080
ENTRYPOINT ["/app/dispatcher-api"]
