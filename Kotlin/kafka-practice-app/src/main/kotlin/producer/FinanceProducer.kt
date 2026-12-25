package co.newheights.producer

import co.newheights.config.producerConfig
import co.newheights.config.requireString
import com.fasterxml.jackson.databind.JsonNode
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.Producer
import org.apache.kafka.clients.producer.ProducerRecord
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.Properties


class FinanceProducer(
    topic: String? = null,
    config: Properties = producerConfig(),
    private val producerFactory: (Properties) -> Producer<String, String> = { KafkaProducer<String, String>(it) },
) : AutoCloseable {

    val log: Logger = LoggerFactory.getLogger(FinanceProducer::class.java)

    val topicName = topic ?: config.requireString("topic.name")

    private val producer: Producer<String, String> = producerFactory(config)

    fun send(payloads: List<JsonNode>) {
        payloads.forEach { payload ->
            val partitionKey = payload.get("business_id").asText()
            val value = payload.toString()
            producer.send(ProducerRecord(topicName, partitionKey, value)) { metadata, ex ->
                if (ex != null) {
                    log.error("Failed to send key=$partitionKey to $topicName", ex)
                } else {
                    log.info(
                        "Sent key=$partitionKey -> ${metadata.topic()}[${metadata.partition()}]@${metadata.offset()}"
                    )
                }
            }
        }
    }

    override fun close() {
        producer.close(Duration.ofSeconds(1))
    }
}
