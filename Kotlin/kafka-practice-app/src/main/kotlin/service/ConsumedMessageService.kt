package co.newheights.service

import co.newheights.config.ConfigLoader
import co.newheights.config.producerClientConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.Producer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.header.Headers
import org.slf4j.LoggerFactory
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Properties

open class ConsumedMessageService(
    config: Properties = ConfigLoader.load(),
    producerFactory: () -> Producer<String, String> = { KafkaProducer(producerClientConfig(config)) },
) : AutoCloseable {

    private val log = LoggerFactory.getLogger(ConsumedMessageService::class.java)

    private val retryTopic: String = config.getProperty("topic.retries.name") ?: "finance-events-retries"
    private val dlqTopic: String = config.getProperty("topic.dlq.name") ?: "finance-events-dlq"

    // Lazy: only connects to Kafka on the first retry/DLQ send.
    private val producer: Producer<String, String> by lazy(producerFactory)
    private var producerStarted = false

    open fun doSomething(record: ConsumerRecord<String, String>) {
        log.info("something has been done! ")
    }

    open fun sendToRetry(record: ConsumerRecord<String, String>, reason: Throwable) {
        val outbound = ProducerRecord(retryTopic, record.key(), record.value())
        copyOriginHeaders(record, outbound.headers())
        outbound.headers().add("x-failure-reason", reason.toString().toByteArray(StandardCharsets.UTF_8))
        outbound.headers().add(
            "x-failure-message",
            (reason.message ?: reason.javaClass.simpleName).toByteArray(StandardCharsets.UTF_8),
        )
        val nextAttempt = (headerValue(record, "x-attempt")?.toIntOrNull() ?: 0) + 1
        outbound.headers().add("x-attempt", nextAttempt.toString().toByteArray(StandardCharsets.UTF_8))
        sendAndWait(outbound)
        log.info("sent record to retries topic")
    }

    open fun sendToDlq(record: ConsumerRecord<String, String>, reason: String) {
        val outbound = ProducerRecord(dlqTopic, record.key(), record.value())
        copyOriginHeaders(record, outbound.headers())
        outbound.headers().add("x-failure-reason", reason.toByteArray(StandardCharsets.UTF_8))
        outbound.headers().add("x-failure-message", reason.toByteArray(StandardCharsets.UTF_8))
        headerValue(record, "x-attempt")?.let {
            outbound.headers().add("x-attempt", it.toByteArray(StandardCharsets.UTF_8))
        }
        sendAndWait(outbound)
        log.info("sent record to DLQ topic. Failure reason: $reason")
    }

    open fun flush() {
        if (producerStarted) producer.flush()
    }

    override fun close() {
        if (producerStarted) {
            producer.flush()
            producer.close(Duration.ofSeconds(5))
        }
    }

    private fun sendAndWait(record: ProducerRecord<String, String>) {
        producerStarted = true
        producer.send(record).get()
    }

    private fun copyOriginHeaders(source: ConsumerRecord<String, String>, headers: Headers) {
        headers.add(
            "x-original-topic",
            (headerValue(source, "x-original-topic") ?: source.topic()).toByteArray(StandardCharsets.UTF_8),
        )
        headers.add(
            "x-original-partition",
            (headerValue(source, "x-original-partition") ?: source.partition().toString())
                .toByteArray(StandardCharsets.UTF_8),
        )
        headers.add(
            "x-original-offset",
            (headerValue(source, "x-original-offset") ?: source.offset().toString())
                .toByteArray(StandardCharsets.UTF_8),
        )
        headers.add(
            "x-original-timestamp",
            (headerValue(source, "x-original-timestamp") ?: source.timestamp().toString())
                .toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun headerValue(record: ConsumerRecord<String, String>, name: String): String? =
        record.headers().lastHeader(name)?.value()?.toString(StandardCharsets.UTF_8)
}
