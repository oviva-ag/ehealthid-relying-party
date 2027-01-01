# Oviva's hardened java-25 image (Distroless, java-launcher, runs as nonroot 65532), published under Apache 2.0.
# Pinned by digest: ghcr tags are not immutable.
FROM ghcr.io/oviva-ag/base-images/java-25:v1.10.0@sha256:f15ee47aa87906cda13cdd54b2c4b201444ba73388ddcb7f9635c5cb9c74d60f

LABEL org.opencontainers.image.source="https://github.com/oviva-ag/ehealthid-relying-party"

# The agent is fetched by the Maven build, see ehealthid-rp/pom.xml
COPY ehealthid-rp/target/opentelemetry-javaagent.jar /opentelemetry-javaagent.jar
COPY ehealthid-rp/target/ehealthid-rp-jar-with-dependencies.jar /deployments/

# Configure the JAVA_OPTIONS, you can add -XshowSettings:vm to also display the heap size.
ENV JAVA_OPTIONS="-javaagent:/opentelemetry-javaagent.jar -XX:-UseBASE64Intrinsics"

# Configure OpenTelemetry
ENV OTEL_JAVAAGENT_DEBUG=false
ENV OTEL_JAVAAGENT_ENABLED=false
ENV OTEL_METRICS_EXPORTER=none
ENV OTEL_LOGS_EXPORTER=none
ENV OTEL_TRACES_EXPORTER=otlp
ENV OTEL_EXPORTER_OTLP_TRACES_PROTOCOL=grpc

## Allowlist instrumented components for faster startup
ENV OTEL_INSTRUMENTATION_COMMON_DEFAULT_ENABLED=false
ENV OTEL_INSTRUMENTATION_JAVA_HTTP_CLIENT_ENABLED=true
ENV OTEL_INSTRUMENTATION_JAXRS_ENABLED=true
ENV OTEL_INSTRUMENTATION_UNDERTOW_ENABLED=true

# The default port, configurable though.
EXPOSE 1234
