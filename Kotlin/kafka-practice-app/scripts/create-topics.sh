#!/usr/bin/env sh
# Usage: ./scripts/create-topics.sh   (run after `docker compose up -d`)
set -e

for topic in finance-events finance-events-retries finance-events-dlq; do
  docker compose exec -T kafka kafka-topics --bootstrap-server localhost:9092 \
    --create --if-not-exists --topic "$topic" --partitions 1 --replication-factor 1
done

docker compose exec -T kafka kafka-topics --bootstrap-server localhost:9092 --list
