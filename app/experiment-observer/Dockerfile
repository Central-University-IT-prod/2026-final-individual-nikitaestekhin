FROM rust:1.93.1-alpine3.22 AS builder

RUN apk add --no-cache \
    protobuf

RUN adduser -u 1000 -D -h /home/rustbuilder -s /bin/sh rustbuilder
USER rustbuilder

WORKDIR /home/rustbuilder/app

COPY --chown=rustbuilder:rustbuilder Cargo.toml Cargo.lock ./
COPY --chown=rustbuilder:rustbuilder build.rs .
COPY --chown=rustbuilder:rustbuilder proto ./proto

RUN mkdir -p src && \
    echo 'fn main() { panic!("build dependencies only"); }' > src/main.rs

RUN cargo build --release --locked

RUN rm -rf src target/release/dsl target/release/build/dsl-*

COPY --chown=rustbuilder:rustbuilder src ./src

RUN cargo build --release --locked



FROM alpine:3.23.3 AS runtime

COPY --from=builder /home/rustbuilder/app/target/release/observer /app/service

USER 10001

WORKDIR /app

EXPOSE 8080

ENTRYPOINT ["/app/service"]
