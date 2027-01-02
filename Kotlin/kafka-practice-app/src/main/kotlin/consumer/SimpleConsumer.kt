package co.newheights.consumer

import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import co.newheights.service.ConsumedMessageService
import co.newheights.validation.FinanceEventValidator
import co.newheights.validation.ValidationResult
import org.apache.kafka.clients.consumer.Consumer
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.errors.WakeupException
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.lang.Exception
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.Properties

class SimpleConsumer(
    val config: Properties = consumerConfig(),
    private val consumerFactory: (Properties) -> Consumer<String, String> = { KafkaConsumer<String, String>(it) },
    private val validator: FinanceEventValidator = FinanceEventValidator(),
    private val service: ConsumedMessageService = ConsumedMessageService(),
) {
    val log: Logger = LoggerFactory.getLogger(SimpleConsumer::class.java)

    val name = config.requireString("topic.name")
    val maxIdlePolls = config.getProperty("idle.polls.max").toInt()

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

    fun runPollLoop(){

        val consumer = consumerFactory(config)
        try {
            consumer.subscribe(listOf(name))
            var emptyPolls = 0
            while(emptyPolls < maxIdlePolls) {
                val records = consumer.poll(Duration.ofMillis(1000))
                if (records.isEmpty) {
                    emptyPolls++
                    continue
                }
                for (record in records) {
                   val validity = processRecord(record)
                    log.debug("validity of record key=${record.key()} value=${record.value()} | offset=${record.offset()} is $validity")
                }
            }
            consumer.commitSync()
        } catch (e:WakeupException){
            log.error("something ", e)
        } finally {
            consumer.close()
        }

    }

    internal fun processRecord(record: ConsumerRecord<String, String>): Boolean {

        return when(val valid = validator.validate(record.value())){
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


    /**
     * FILL IN: generic retry with exponential backoff.
     *
     * Wraps a block of work (in practice: `processRecord`) and re-runs it
     * when a *retryable* failure occurs, waiting a little longer each time
     * so a struggling dependency (DB, HTTP API, …) can recover.
     *
     * Suggested shape:
     *   var attempt = 1
     *   var backoff = initialBackoff
     *   while (true) {
     *       try {
     *           return block(attempt)
     *       } catch (e: Exception) {
     *           // TODO(you): decide if this failure is worth another try.
     *           //   isRetryable(e) — see below. If not, rethrow.
     *           // TODO(you): if attempt == maxAttempts, give up:
     *           //   - log the failure with full context (topic/partition/offset!)
     *   //   - rethrow, or return a sealed TryResult if you prefer
     *           //     no-exception flow control. Tomorrow: the give-up path
     *           //   becomes `sendToDeadLetterQueue(record, e)`.
     *           // TODO(you): sleep for `backoff` — inject a `sleeper:
     *           //   (Duration) -> Unit` lambda (like `consumerFactory`) so
     *           //   tests don't really sleep!
     *           // backoff *= 2  (exponential backoff; consider a maxBackoff cap)
     *           // attempt++
     *       }
     *   }
     *
     * Design question worth deciding BEFORE coding: should a retryable failure
     * be retried *inside* the poll loop (blocks the loop; watch
     * max.poll.interval.ms — see
     * https://kafka.apache.org/documentation/#consumerconfigs) or by
     * re-delivering the record (non-blocking retries, e.g. retry topics)?
     * For practice-app scale, in-loop with a small attempt count is fine —
     * but read up on the trade-off.
     */
    internal fun <T> withRetry(
        maxAttempts: Int = 3,
        initialBackoff: Duration = Duration.ofMillis(500),
        maxBackoff: Duration = Duration.ofSeconds(10),
        sleeper: (Duration) -> Unit = { Thread.sleep(it.toMillis()) },
        block: (attempt: Int) -> T,
    ): T =
        TODO("Retry block(attempt) with exponential backoff until attempts are exhausted")


    internal fun isRetryable(e: Exception): Boolean {
        return when (e) {
            //transient examples
            is SocketTimeoutException -> true
            //all others?
            else -> false
        }
    }


    /**
     * FILL IN TOMORROW: where exhausted/invalid records go.
     *
     * Today: leave this alone. When retries are exhausted — or a record is
     * permanently invalid — route it here instead of dropping it:
     *   producer.send(ProducerRecord(dlqTopicName, record.key(), record.value() + failure metadata))
     * Then commit the original offset so the group moves past it.
     */
    internal fun sendToDeadLetterQueue(record: ConsumerRecord<String, String>, reason: Throwable) {

        TODO("Tomorrow: produce the record + failure metadata to the DLQ topic")
    }
}
