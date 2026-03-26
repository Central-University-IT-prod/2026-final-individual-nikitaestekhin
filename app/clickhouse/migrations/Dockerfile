FROM node:20-alpine

RUN npm install -g clickhouse-migrations

RUN addgroup -g 1001 -S appgroup && \
    adduser -u 1001 -S appuser -G appgroup

WORKDIR /app

COPY --chown=appuser:appgroup ./ch_migrations /app/migrations

RUN chown -R appuser:appgroup /app

USER appuser

ENV CH_MIGRATIONS_HOST=http://clickhouse:8123
ENV CH_MIGRATIONS_USER=admin
ENV CH_MIGRATIONS_PASSWORD=admin
ENV CH_MIGRATIONS_DB=ab_platform
ENV CH_MIGRATIONS_HOME=/app/migrations
ENV CH_MIGRATIONS_TIMEOUT=60000

ENTRYPOINT ["clickhouse-migrations", "migrate"]