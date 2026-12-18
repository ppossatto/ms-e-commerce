# ClickHouse migrations

SQL files here are run by the ClickHouse image **only when the data volume is empty**, in file name order (`001_<description>.sql`, `002_...`).

The `analytics` database is created by the container (`CLICKHOUSE_DB`), so files only create tables and views inside it.

Per analytic Kafka topic (#13, after Apicurio in #10):

1. `Kafka` engine table: `kafka_format = 'AvroConfluent'`, `format_avro_schema_registry_url` pointing at Apicurio's ccompat API, its own consumer group.
2. `MergeTree` table with the columns kept for analysis. **No personal data**: only ids, amounts, statuses and dates.
3. Materialized view from (1) into (2).

To apply a new file to an existing local volume, run it by hand:

```bash
docker compose exec -T clickhouse clickhouse-client --user "$CLICKHOUSE_ADMIN_USER" --password "$CLICKHOUSE_ADMIN_PASSWORD" --multiquery < data/clickhouse/migrations/<file>.sql
```
