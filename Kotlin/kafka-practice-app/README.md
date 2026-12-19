# kafka-practice-app
 An application to practice with Kotlin + Kafka
 
# Scenario/idea
You are building a finance application. You must consume from a topic, `finance-events` and process them to make agentic decisions later. 
This application, `kafka-practice-app` walks through ideas relating to kafka that we see in scaled systems. 


# core concepts
- schema validation
- resilient consumer
- dead letter queue
- retry



# running locally

Prerequisites: Docker Desktop running, JDK 24 (`sdk default java 24.0.2-oracle` or `export JAVA_HOME=$(/usr/libexec/java_home -v 24)`).

1. Spin up Zookeeper + Kafka (the included `docker-compose.yml` runs one broker; the topic is created in the next step):
   ```bash
   docker compose up -d
   ```

2. Create and verify the topic (run inside the broker container, where `localhost:9092` resolves to the broker):
   ```bash
   docker compose exec kafka kafka-topics --bootstrap-server localhost:9092 \
     --create --if-not-exists --topic finance-events --partitions 1 --replication-factor 1

   docker compose exec kafka kafka-topics --bootstrap-server localhost:9092 --list
   # finance-events
   ```

3. Run the tests:
   ```bash
   ./gradlew test
   ```

4. Run the application (generates 25 random `FinanceEvent` payloads, produces them to `finance-events`, then consumes and prints each record):
   ```bash
   ./gradlew run
   ```

5. Tear down:
   ```bash
   docker compose down
   ```


todo:
- schema validation
- pool loop
- enrich tests
- extend the consumer to produce to outbox table in local relational db instance
- resilient consumer
- dead letter queue
- retry
- redefine this as a mono-repo
- build a transformer app -> a scenario where we have to produce to a new topic after changing something about the data. 
- build an outbox publisher app for outbox pattern. 
  - simpleConsumer -> transformer -> outbox -> outbox publisher -> topic #2  -> consumer 2 -> outbox_table2
- build integration tests self-contained within the monorepo
