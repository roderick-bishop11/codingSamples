package co.newheights.consumer

import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import co.newheights.validation.FinanceEventValidator
import co.newheights.validation.ValidationResult
import org.apache.kafka.clients.consumer.Consumer
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.Properties

class SimpleConsumer(
    val config: Properties = consumerConfig(),
    private val consumerFactory: (Properties) -> Consumer<String, String> = { KafkaConsumer<String, String>(it) },
    private val validator: FinanceEventValidator = FinanceEventValidator()
) {
    val log: Logger = LoggerFactory.getLogger(SimpleConsumer::class.java)

    val name = config.requireString("topic.name")

    fun runConsumer() {
        val consumer = consumerFactory(config)


        try {
            consumer.subscribe(listOf(name))
            val records = consumer.poll(Duration.ofMillis(1000))
            log.info("Consuming ${records.count()} records.")
            for (record in records) {
                when (val result = validator.validate(record.value())) {
                    is ValidationResult.Valid -> log.info(
                        "Received message: key=${record.key()}, value=${record.value()}, " +
                                "partition=${record.partition()}, offset=${record.offset()}"
                    )
                    is ValidationResult.Invalid -> log.warn(
                        "Rejected invalid record: key=${record.key()}, partition=${record.partition()}, " +
                                "offset=${record.offset()}, reasons=${result.reasons}"
                    )
                }
            }
        } finally {
            consumer.close()
        }
    }
}
