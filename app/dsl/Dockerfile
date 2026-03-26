FROM rust:1.93.1-alpine3.22 AS builder

RUN apk add --no-cache \
    protobuf

RUN adduser -u 1000 -D -h /home/rustbuilder -s /bin/sh rustbuilder
USER rustbuilder

WORKDIR /home/rustbuilder/app

COPY --chown=rustbuilder:rustbuilder Cargo.toml Cargo.lock ./
COPY --chown=rustbuilder:rustbuilder dsl.pest .
COPY --chown=rustbuilder:rustbuilder build.rs .
COPY --chown=rustbuilder:rustbuilder proto ./proto

RUN mkdir -p src && \
    echo 'fn main() { panic!("build dependencies only"); }' > src/main.rs

RUN cargo build --release --locked

RUN rm -rf src target/release/dsl target/release/build/dsl-*

COPY --chown=rustbuilder:rustbuilder src ./src

RUN cargo build --release --locked



FROM alpine:3.23.3 AS runtime

COPY --from=builder /home/rustbuilder/app/target/release/dsl /app/grpc-server

RUN GRPC_HEALTH_PROBE_VERSION=v0.4.45 && \
    wget -qO/bin/grpc_health_probe https://github.com/grpc-ecosystem/grpc-health-probe/releases/download/${GRPC_HEALTH_PROBE_VERSION}/grpc_health_probe-linux-amd64 && \
    chmod +x /bin/grpc_health_probe

USER 10001

WORKDIR /app

EXPOSE 50051

ENTRYPOINT ["/app/grpc-server"]