package co.newheights.service

import co.newheights.config.producerConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.Producer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.header.Headers
import org.slf4j.LoggerFactory

open class ConsumedMessageService(
    private val retryTopic: String = "finance-events-retries",
    private val dlqTopic: String = "finance-events-dlq",
    producerFactory: () -> Producer<String, String> = { KafkaProducer(producerConfig()) },
) {

    private val log = LoggerFactory.getLogger(ConsumedMessageService::class.java)

    // Lazy: only connects to Kafka on the first retry/DLQ send.
    private val producer: Producer<String, String> by lazy(producerFactory)

    open fun doSomething(record: ConsumerRecord<String, String>) {
        log.info("something has been done! ")
    }

    open fun sendToRetry(record: ConsumerRecord<String, String>, reason: Throwable) {
        val record = ProducerRecord<String, String>(retryTopic, record.partition(), record.key(),
            record.value())
        record.headers().add("x-original-topic", record.topic().toByteArray())
        record.headers().add("x-failure-reason", reason.toString().toByteArray())
        record.headers().add("x-failure-message", reason.message!!.toByteArray())
        producer.send(record).get()
        log.info("sent record to retries topic")
    }

    open fun sendToDlq(record: ConsumerRecord<String, String>, reason: String) {
        val record = ProducerRecord(dlqTopic, record.partition(), record.key(),
            record.value())
        record.headers().add("x-original-topic", record.topic().toByteArray())
        record.headers().add("x-failure-reason", reason.toByteArray())
        record.headers().add("x-failure-message", reason.toByteArray())
        publish(record)
        log.info("sent record to DLQ topic. Failure reason: $reason")
    }

    private fun publish(record: ProducerRecord<String, String>){
        producer.send(record)
    }
}
