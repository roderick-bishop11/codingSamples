package co.newheights.consumer

import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import co.newheights.service.ConsumedMessageService
import co.newheights.validation.FinanceEventValidator
import co.newheights.validation.ValidationResult
import org.apache.kafka.clients.consumer.Consumer
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.consumer.OffsetAndMetadata
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.errors.WakeupException
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.net.SocketTimeoutException
import java.time.Duration

import java.util.Properties

class SimpleConsumer(
    val config: Properties = consumerConfig(),
    private val consumerFactory: (Properties) -> Consumer<String, String> = { KafkaConsumer<String, String>(it) },
    private val validator: FinanceEventValidator = FinanceEventValidator(),
    private val service: ConsumedMessageService = ConsumedMessageService(),
    private val sleeper: (Duration) -> Unit = { Thread.sleep(it.toMillis()) },
) {
    val log: Logger = LoggerFactory.getLogger(SimpleConsumer::class.java)

    val name = config.requireString("topic.name")
    val maxIdlePolls: Int = config.getProperty("idle.polls.max")?.toInt() ?: 5
    val maxAttempts: Int = config.getProperty("retries.max")?.toInt() ?: 3
    val initialBackoff: Duration = config.getProperty("retries.backoff.min")?.toLong()
        ?.let { Duration.ofSeconds(it) } ?: Duration.ofMillis(500)
    val maxBackoff: Duration = config.getProperty("retries.backoff.max")?.toLong()
        ?.let { Duration.ofSeconds(it) } ?: Duration.ofSeconds(10)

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

    fun runPollLoop() {
        val consumer = consumerFactory(config)
        try {
            consumer.subscribe(listOf(name))
            var emptyPolls = 0
            while (emptyPolls < maxIdlePolls) {
                val records = consumer.poll(Duration.ofMillis(1000))
                if (records.isEmpty) {
                    emptyPolls++
                    continue
                }
                emptyPolls = 0
                for (record in records) {
                    try {
                        val handled = withRetry(
                            maxAttempts = maxAttempts,
                            initialBackoff = initialBackoff,
                            maxBackoff = maxBackoff,
                            sleeper = sleeper,
                            block = { attempt -> processRecord(record) }
                        )
                        if (!handled) {
                            log.info(
                                "record has failed. Key:${record.key()} | partition:${record.partition()} | Offset:${record.offset()}"
                            )
                            service.sendToDlq(record, "invalid payload")
                        }
                    } catch (e: Exception) {
                        when(isRetryable(e)){
                            true -> {
                                    service.sendToRetry(record, e)
                            }
                            false -> {
                                service.sendToDlq(record,e.toString())
                            }
                        }
                    }
                }
                val offsetMap = records.groupBy { TopicPartition(it.topic(), it.partition()) }
                    .mapValues { (_, recordsInPartition) ->
                        val maxOffset = recordsInPartition.maxOf { it.offset() }
                        OffsetAndMetadata(maxOffset + 1)
                    }
                consumer.commitSync(offsetMap)
            }
        } catch (e: WakeupException) {
            log.error("Consumer shutdown requested", e)
        } finally {
            consumer.close()
        }
    }

    internal fun processRecord(record: ConsumerRecord<String, String>): Boolean {
        return when (val valid = validator.validate(record.value())) {
            is ValidationResult.Valid -> {
                service.doSomething(record)
                log.info("this record is valid and has been sent to the service.")
                true
            }
            is ValidationResult.Invalid -> {
                log.error("reasons this payload was invalid: {}", valid.reasons)
                false
            }
        }
    }

    // todo: introduce Jitter
    internal fun <T> withRetry(
        maxAttempts: Int = 3,
        initialBackoff: Duration = Duration.ofMillis(500),
        maxBackoff: Duration = Duration.ofSeconds(10),
        sleeper: (Duration) -> Unit = { Thread.sleep(it.toMillis()) },
        block: (attempt: Int) -> T,
    ): T {
        var attempt = 0
        var backoff = initialBackoff
        while (true) {
            try {
                return block(attempt)
            } catch (e: Exception) {
                if (!isRetryable(e) || attempt >= maxAttempts - 1) throw e
                sleeper(backoff)
                backoff = minOf(backoff.multipliedBy(2), maxBackoff)
                attempt++
            }
        }
    }

    internal fun isRetryable(e: Exception): Boolean {
        return when (e) {
            is SocketTimeoutException -> true
            is org.apache.kafka.common.errors.TimeoutException -> true
            else -> false
        }
    }
}
