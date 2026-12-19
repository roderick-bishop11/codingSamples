package co.newheights.consumer

import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.Properties

class SimpleConsumer(val config: Properties = consumerConfig()) {
    val log: Logger = LoggerFactory.getLogger(SimpleConsumer::class.java)

    val name = config.requireString("topic.name")

    fun runConsumer() {
        val consumer = KafkaConsumer<String, String>(config)

        consumer.subscribe(listOf(name))

        try {
            val records = consumer.poll(Duration.ofMillis(1000))
            log.info("Consuming ${records.count()} records.")
            for (record in records) {
                log.info(
                    "Received message: key=${record.key()}, value=${record.value()}, " +
                        "partition=${record.partition()}, offset=${record.offset()}"
                )
            }
        } finally {
            consumer.close()
        }
    }
}
