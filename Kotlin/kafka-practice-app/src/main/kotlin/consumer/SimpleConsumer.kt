package co.newheights.consumer

import co.newheights.config.ConfigLoader
import co.newheights.config.JsonMapper
import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import co.newheights.service.CircuitBreaker
import co.newheights.service.CircuitOpenException
import co.newheights.service.ConsumedMessageService
import co.newheights.service.InMemoryProcessedEventStore
import co.newheights.service.ProcessedEventStore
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
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Properties
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.Random

class SimpleConsumer(
    val config: Properties = ConfigLoader.load(),
    private val consumerFactory: (Properties) -> Consumer<String, String> = {
        KafkaConsumer<String, String>(consumerConfig(it))
    },
    private val validator: FinanceEventValidator = FinanceEventValidator(),
    private val service: ConsumedMessageService = ConsumedMessageService(config),
    private val sleeper: (Duration) -> Unit = { Thread.sleep(it.toMillis()) },
    private val random: Random = Random.Default,
    private val store: ProcessedEventStore = InMemoryProcessedEventStore(),
    private val breaker: CircuitBreaker = CircuitBreaker(
        failureThreshold = config.getProperty("circuit.failure.threshold")?.toInt() ?: 5,
        openDuration = Duration.ofMillis(config.getProperty("circuit.open.ms")?.toLong() ?: 10_000),
    ),
) : AutoCloseable {
    val log: Logger = LoggerFactory.getLogger(SimpleConsumer::class.java)

    val name = config.requireString("topic.name")
    val retryTopic: String = config.getProperty("topic.retries.name") ?: "finance-events-retries"
    val maxIdlePolls: Int = config.getProperty("idle.polls.max")?.toInt() ?: 5
    val maxAttempts: Int = config.getProperty("retries.max")?.toInt() ?: 3
    val maxRetryTopicAttempts: Int = config.getProperty("retries.topic.max")?.toInt() ?: 3
    val initialBackoff: Duration = config.getProperty("retries.backoff.min")?.toLong()
        ?.let { Duration.ofSeconds(it) } ?: Duration.ofMillis(500)
    val maxBackoff: Duration = config.getProperty("retries.backoff.max")?.toLong()
        ?.let { Duration.ofSeconds(it) } ?: Duration.ofSeconds(10)
    val downstreamTimeout: Duration =
        Duration.ofMillis(config.getProperty("downstream.timeout.ms")?.toLong() ?: 2_000)

    private val downstreamExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "downstream-call").apply { isDaemon = true }
    }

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
        pollUntilIdle(name)
    }

    fun runRetryPollLoop() {
        pollUntilIdle(retryTopic)
    }

    private fun pollUntilIdle(topic: String) {
        val consumer = consumerFactory(config)
        val shutdownHook = Thread({ consumer.wakeup() }, "kafka-consumer-wakeup")
        Runtime.getRuntime().addShutdownHook(shutdownHook)
        try {
            consumer.subscribe(listOf(topic))
            var emptyPolls = 0
            while (emptyPolls < maxIdlePolls) {
                val records = consumer.poll(Duration.ofMillis(1000))
                if (records.isEmpty) {
                    emptyPolls++
                    continue
                }
                emptyPolls = 0
                for (record in records) {
                    handleRecord(record)
                }
                service.flush()
                val offsetMap = records.groupBy { TopicPartition(it.topic(), it.partition()) }
                    .mapValues { (_, recordsInPartition) ->
                        val maxOffset = recordsInPartition.maxOf { it.offset() }
                        OffsetAndMetadata(maxOffset + 1)
                    }
                consumer.commitSync(offsetMap)
            }
        } catch (e: WakeupException) {
            log.info("Consumer shutdown requested")
        } finally {
            runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
            consumer.close()
        }
    }

    internal fun handleRecord(record: ConsumerRecord<String, String>) {
        val id = dedupeKey(record)
        if (store.alreadyProcessed(id)) {
            log.info("skipping duplicate event id=$id")
            return
        }
        if (!breaker.allowRequest()) {
            routeRetryOrDlq(record, CircuitOpenException())
            return
        }
        try {
            val handled = withRetry(
                maxAttempts = maxAttempts,
                initialBackoff = initialBackoff,
                maxBackoff = maxBackoff,
                sleeper = sleeper,
                random = random,
                block = { processRecord(record) }
            )
            if (!handled) {
                log.info(
                    "record has failed. Key:${record.key()} | partition:${record.partition()} | Offset:${record.offset()}"
                )
                service.sendToDlq(record, "invalid payload")
                store.markProcessed(id)
            } else {
                breaker.onSuccess()
                store.markProcessed(id)
            }
        } catch (e: Exception) {
            if (isRetryable(e)) breaker.onFailure()
            when {
                isRetryable(e) || e is CircuitOpenException -> routeRetryOrDlq(record, e)
                else -> {
                    service.sendToDlq(record, e.toString())
                    store.markProcessed(id)
                }
            }
        }
    }

    internal fun processRecord(record: ConsumerRecord<String, String>): Boolean {
        return when (val valid = validator.validate(record.value())) {
            is ValidationResult.Valid -> {
                callDownstream(record)
                log.info("this record is valid and has been sent to the service.")
                true
            }
            is ValidationResult.Invalid -> {
                log.error("reasons this payload was invalid: {}", valid.reasons)
                false
            }
        }
    }

    internal fun <T> withRetry(
        maxAttempts: Int = 3,
        initialBackoff: Duration = Duration.ofMillis(500),
        maxBackoff: Duration = Duration.ofSeconds(10),
        sleeper: (Duration) -> Unit = { Thread.sleep(it.toMillis()) },
        random: Random = this.random,
        block: (attempt: Int) -> T,
    ): T {
        var attempt = 0
        var backoff = initialBackoff
        while (true) {
            try {
                return block(attempt)
            } catch (e: Exception) {
                if (!isRetryable(e) || attempt >= maxAttempts - 1) throw e
                sleeper(fullJitter(backoff, random))
                backoff = minOf(backoff.multipliedBy(2), maxBackoff)
                attempt++
            }
        }
    }

    internal fun fullJitter(backoff: Duration, random: Random = this.random): Duration {
        val cap = backoff.toMillis().coerceAtLeast(0)
        if (cap == 0L) return Duration.ZERO
        return Duration.ofMillis(random.nextLong(cap + 1))
    }

    internal fun isRetryable(e: Exception): Boolean {
        return when (e) {
            is SocketTimeoutException -> true
            is TimeoutException -> true
            is org.apache.kafka.common.errors.TimeoutException -> true
            else -> false
        }
    }

    override fun close() {
        downstreamExecutor.shutdownNow()
        service.close()
    }

    private fun callDownstream(record: ConsumerRecord<String, String>) {
        val future = downstreamExecutor.submit { service.doSomething(record) }
        try {
            future.get(downstreamTimeout.toMillis(), TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            throw SocketTimeoutException("downstream call timed out after ${downstreamTimeout.toMillis()}ms")
        } catch (e: ExecutionException) {
            when (val cause = e.cause) {
                is Exception -> throw cause
                is Error -> throw cause
                else -> throw e
            }
        }
    }

    private fun routeRetryOrDlq(record: ConsumerRecord<String, String>, reason: Throwable) {
        val attempt = headerValue(record, "x-attempt")?.toIntOrNull() ?: 0
        if (record.topic() == retryTopic && attempt >= maxRetryTopicAttempts) {
            service.sendToDlq(record, reason.toString())
            store.markProcessed(dedupeKey(record))
        } else {
            service.sendToRetry(record, reason)
        }
    }

    private fun dedupeKey(record: ConsumerRecord<String, String>): String {
        val eventId = runCatching {
            JsonMapper.shared.readTree(record.value())?.get("id")?.asText()
        }.getOrNull()
        if (!eventId.isNullOrBlank() && eventId != "null") return eventId
        if (!record.key().isNullOrBlank()) return "key:${record.key()}"
        return "${record.topic()}-${record.partition()}-${record.offset()}"
    }

    private fun headerValue(record: ConsumerRecord<String, String>, name: String): String? =
        record.headers().lastHeader(name)?.value()?.toString(StandardCharsets.UTF_8)
}
