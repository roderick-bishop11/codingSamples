package co.newheights.consumer

import co.newheights.service.ConsumedMessageService
import org.apache.kafka.clients.admin.AdminClient
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.serialization.StringDeserializer
import org.apache.kafka.common.serialization.StringSerializer
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.testcontainers.DockerClientFactory
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.kafka.ConfluentKafkaContainer
import org.testcontainers.utility.DockerImageName
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Testcontainers(disabledWithoutDocker = true)
class ResilientConsumerIT {

    companion object {
        @Container
        @JvmStatic
        val kafka = ConfluentKafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.8.0"))
    }

    @Test
    fun `failures poison and duplicates are handled without loss`() {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable, "Docker is required for this test")

        val suffix = UUID.randomUUID().toString().take(8)
        val mainTopic = "finance-events-$suffix"
        val retryTopic = "finance-events-retries-$suffix"
        val dlqTopic = "finance-events-dlq-$suffix"
        createTopics(mainTopic, retryTopic, dlqTopic)

        val happy = payload(101, 1001)
        val transient = payload(102, 1002)
        val retryThenOk = payload(103, 1003)
        val poison = "{not-json"
        val alwaysFail = payload(104, 1004)
        val duplicate = payload(105, 1005)

        produce(
            mainTopic,
            listOf(
                "k-happy" to happy,
                "k-transient" to transient,
                "k-retry" to retryThenOk,
                "k-poison" to poison,
                "k-fail" to alwaysFail,
                "k-dup" to duplicate,
                "k-dup" to duplicate,
            ),
        )

        val processed = ConcurrentHashMap.newKeySet<Long>()
        val calls = ConcurrentHashMap<Long, AtomicInteger>()
        val service = object : ConsumedMessageService(appConfig(mainTopic, retryTopic, dlqTopic)) {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                val id = record.value().substringAfter("\"id\":").substringBefore(",").substringBefore("}").trim().toLong()
                val n = calls.computeIfAbsent(id) { AtomicInteger() }.incrementAndGet()
                when (id) {
                    102L -> if (n < 3) throw org.apache.kafka.common.errors.TimeoutException("transient")
                    103L -> if (n < 4) throw org.apache.kafka.common.errors.TimeoutException("needs retry topic")
                    104L -> throw org.apache.kafka.common.errors.TimeoutException("always fails")
                }
                processed += id
            }
        }

        val started = System.currentTimeMillis()
        SimpleConsumer(appConfig(mainTopic, retryTopic, dlqTopic), service = service, sleeper = {}).use { consumer ->
            consumer.runPollLoop()
            consumer.runRetryPollLoop()
            consumer.runRetryPollLoop()
            consumer.runRetryPollLoop()
        }
        val elapsedMs = System.currentTimeMillis() - started

        val dlq = drain(dlqTopic)
        val retryRecords = drain(retryTopic)

        assertEquals(setOf(101L, 102L, 103L, 105L), processed)
        assertEquals(1, calls[105L]?.get())
        assertTrue(dlq.any { it.value() == poison })
        assertTrue(dlq.any { it.value().contains("\"id\": 104") || it.value().contains("\"id\":104") })
        val poisonRecord = dlq.first { it.value() == poison }
        assertEquals(mainTopic, header(poisonRecord, "x-original-topic"))
        assertEquals("invalid payload", header(poisonRecord, "x-failure-reason"))
        assertTrue(header(poisonRecord, "x-original-partition").isNotBlank())
        assertTrue(header(poisonRecord, "x-original-offset").isNotBlank())
        assertTrue(header(poisonRecord, "x-original-timestamp").isNotBlank())
        assertTrue(retryRecords.any { it.value().contains("\"id\": 103") || it.value().contains("\"id\":103") })
        assertTrue(processed.none { it == 104L })

        println(
            "IT metrics: elapsedMs=$elapsedMs processed=${processed.size} " +
                "dlq=${dlq.size} retryRecords=${retryRecords.size} " +
                "downstreamCalls=${calls.mapValues { it.value.get() }}",
        )
    }

    private fun appConfig(main: String, retry: String, dlq: String) = Properties().apply {
        setProperty("bootstrap.servers", kafka.bootstrapServers)
        setProperty("topic.name", main)
        setProperty("topic.retries.name", retry)
        setProperty("topic.dlq.name", dlq)
        setProperty("group.id", "it-${UUID.randomUUID()}")
        setProperty("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("auto.offset.reset", "earliest")
        setProperty("enable.auto.commit", "false")
        setProperty("idle.polls.max", "3")
        setProperty("retries.max", "3")
        setProperty("retries.backoff.min", "0")
        setProperty("retries.backoff.max", "0")
        setProperty("retries.topic.max", "3")
        setProperty("downstream.timeout.ms", "2000")
        setProperty("circuit.failure.threshold", "50")
        setProperty("circuit.open.ms", "10000")
    }

    private fun payload(id: Long, businessId: Long) =
        """
        {
          "eventType": "OPEN",
          "timestamp": 1700000000000,
          "id": $id,
          "name": "Acme Corp",
          "ticker": "ACME",
          "business_id": $businessId,
          "form_number": null,
          "price": 10.5,
          "contents": "{}"
        }
        """.trimIndent()

    private fun createTopics(vararg names: String) {
        AdminClient.create(mapOf(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers)).use { admin ->
            admin.createTopics(names.map { NewTopic(it, 1, 1) }).all().get()
        }
    }

    private fun produce(topic: String, records: List<Pair<String, String>>) {
        val props = Properties().apply {
            setProperty(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.bootstrapServers)
            setProperty(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
            setProperty(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
        }
        KafkaProducer<String, String>(props).use { producer ->
            records.forEach { (key, value) ->
                producer.send(ProducerRecord(topic, key, value)).get()
            }
        }
    }

    private fun drain(topic: String): List<ConsumerRecord<String, String>> {
        val props = Properties().apply {
            setProperty(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.bootstrapServers)
            setProperty(ConsumerConfig.GROUP_ID_CONFIG, "drain-${UUID.randomUUID()}")
            setProperty(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
            setProperty(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
            setProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
        }
        KafkaConsumer<String, String>(props).use { consumer ->
            consumer.subscribe(listOf(topic))
            val found = mutableListOf<ConsumerRecord<String, String>>()
            val deadline = System.currentTimeMillis() + 8_000
            var empty = 0
            while (System.currentTimeMillis() < deadline && empty < 3) {
                val records = consumer.poll(Duration.ofMillis(400))
                if (records.isEmpty) empty++ else {
                    empty = 0
                    records.forEach { found += it }
                }
            }
            return found
        }
    }

    private fun header(record: ConsumerRecord<String, String>, name: String): String =
        record.headers().lastHeader(name).value().toString(StandardCharsets.UTF_8)
}
