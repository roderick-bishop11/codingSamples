# kafka-practice-app
 An application to practice with Kotlin + Kafka
 
# Scenario/idea
You are building a finance application. You must consume from a topic, `finance-events` and process them to make agentic decisions later. 
This application, `kafka-practice-app` walks through ideas relating to kafka that we see in scaled systems. 


# core concepts
- schema validation ✅
- resilient consumer ✅
- dead letter queue ✅
- retry ✅



# running locally

Prerequisites: Docker Desktop running, JDK 24 (`sdk default java 24.0.2-oracle` or `export JAVA_HOME=$(/usr/libexec/java_home -v 24)`).

1. Spin up Zookeeper + Kafka (the included `docker-compose.yml` runs one broker; the topic is created in the next step):
   ```bash
   docker compose up -d
   ```

2. Create and verify the topics (run inside the broker container, where `localhost:9092` resolves to the broker):
   ```bash
    ./scripts/create-topics.sh


   docker compose exec kafka kafka-topics --bootstrap-server localhost:9092 --list
   # finance-events
   # finance-events-retries
   # finance-events-dlq
   ```

3. Run the tests:
   ```bash
   ./gradlew test
   ```
   Unit tests do not need a broker. `ResilientConsumerIT` starts Kafka (`confluentinc/cp-kafka:7.8.0`, KRaft) with Testcontainers and needs Docker. If Docker is missing, that class is skipped.

4. Run the application (generates 25 random `FinanceEvent` payloads, produces them to `finance-events`, then consumes the main topic and the retry topic):
   ```bash
   ./gradlew run
   ```

5. Tear down:
   ```bash
   docker compose down
   ```

The consumer is at-least-once: offsets are committed only after the record is processed or handed to retry/DLQ, and the producer is flushed first. A crash between those steps can redeliver. Processing is keyed on the event `id` in an in-memory store so a redelivery in the same process is not applied twice. Swap `ProcessedEventStore` if you need that to survive restarts.


todo:
- extend the consumer to produce to outbox table in local relational db instance
- redefine this as a mono-repo
- build a transformer app -> a scenario where we have to produce to a new topic after changing something about the data. 
- build an outbox publisher app for outbox pattern. 
  - simpleConsumer -> transformer -> outbox -> outbox publisher -> topic #2  -> consumer 2 -> outbox_table2
- persist the dedupe store
