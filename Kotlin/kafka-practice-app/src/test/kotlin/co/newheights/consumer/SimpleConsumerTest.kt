package co.newheights.consumer

import co.newheights.captureLogs
import co.newheights.config.ConfigLoader
import co.newheights.config.consumerConfig
import co.newheights.config.producerConfig
import co.newheights.config.requireString
import co.newheights.generator.JsonGenerator
import co.newheights.messages
import co.newheights.service.ConsumedMessageService
import co.newheights.validation.FinanceEventValidator
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ObjectNode
import kotlinx.io.IOException
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.MockConsumer
import org.apache.kafka.clients.consumer.OffsetResetStrategy
import org.apache.kafka.common.KafkaException
import org.apache.kafka.common.TopicPartition
import org.junit.jupiter.api.assertThrows
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

open class RecordingService: ConsumedMessageService(){
    val recordsSentToService = mutableListOf<ConsumerRecord<String, String>>()
    val recordsSentToRetries = mutableListOf<ConsumerRecord<String,String>>()
    val recordsSentToDLQ = mutableListOf<ConsumerRecord<String, String>>()

    override fun doSomething(record: ConsumerRecord<String, String>){
        recordsSentToService+=record
        super.doSomething(record)
    }

    override fun sendToDlq(record: ConsumerRecord<String, String>, reason: String) {
        recordsSentToDLQ+=record
    }

    override fun sendToRetry(record: ConsumerRecord<String, String>, reason: Throwable) {
        recordsSentToRetries+=record
    }
}

class SimpleConsumerTest {

    private val validator = FinanceEventValidator()
    private fun validConfig() = Properties().apply {
        setProperty("bootstrap.servers", "localhost:9092")
        setProperty("topic.name", "some-topic")
        setProperty("group.id", "some-group")
        setProperty("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("auto.offset.reset", "latest")
        setProperty("enable.auto.commit", "true")
        setProperty("idle.polls.max", "2")
        setProperty("retries.backoff.min", "1")
        setProperty("retries.backoff.max", "3")
        setProperty("retries.max", "3")
        setProperty("retries.topic.max", "3")
        setProperty("topic.retries.name", "some-topic-retries")
        setProperty("topic.dlq.name", "some-topic-dlq")
        setProperty("circuit.failure.threshold", "50")
        setProperty("downstream.timeout.ms", "2000")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
    }

    private fun mockConsumer() = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)

    private fun toConsumerRecordsList(
        payloads: List<JsonNode>,
        topic: String = "some-topic",
        partition: Int = 0,
    ): List<ConsumerRecord<String, String>> =
        payloads.mapIndexed { index, payload ->
            ConsumerRecord(
                topic,
                partition,
                index.toLong(),
                payload.get("business_id").asText(),
                payload.toString()
            )

        }



    /**
     * Queues records so they are returned by the next poll() on a MockConsumer.
     * MockConsumer requires the record's partition to be assigned before addRecord().
     */
    private fun MockConsumer<String, String>.queueRecords(vararg records: ConsumerRecord<String, String>) {
        val partitions = records.map { TopicPartition(it.topic(), it.partition()) }.toSet()
        updateBeginningOffsets(
            partitions.associateWith { partition ->
                records
                    .filter { it.topic() == partition.topic() && it.partition() == partition.partition() }
                    .minOf { it.offset() }
            }
        )
        schedulePollTask {
            rebalance(partitions)
            records.forEach { addRecord(it) }
        }
    }

    @Test
    fun happyPathTest(){
        val config = validConfig()
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        val data = JsonGenerator().generateData(10)
        val records = toConsumerRecordsList(data)
        mockConsumer.queueRecords(*records.toTypedArray())
        val testConsumer = SimpleConsumer(config,  { mockConsumer}, validator)

        val logs = captureLogs(SimpleConsumer::class.java.name){
            testConsumer.runConsumer()
        }

        assertEquals(setOf("some-topic"), mockConsumer.subscription())
        assertEquals(Duration.ofMillis(1000), mockConsumer.lastPollTimeout())
        assertTrue(mockConsumer.closed())

        val messages = logs.messages()
        assertTrue ( messages.any { it == "Consuming 10 records." })

    }


    @Test
    fun invalidTopicTest(){
        val testConfig = validConfig().apply { setProperty("topic.name", "") }

        val result = assertThrows<IllegalArgumentException> {
            SimpleConsumer(testConfig)
        }

        assertEquals("Missing required configuration key: topic.name", result.message)
    }


    @Test
    fun consumesZeroRecords(){
        val testConfig = validConfig()
        val mockConsumer = mockConsumer()
        val simpleConsumer = SimpleConsumer(testConfig, {mockConsumer}, validator)

        simpleConsumer.runConsumer()


        assertTrue{ mockConsumer.subscription() == setOf("some-topic") }
        assertTrue{mockConsumer.lastPollTimeout() == Duration.ofMillis(1000) }
        assertTrue{mockConsumer.closed()}

    }


    @Test
    fun pollFailureStillClosesConsumer() {

        val mockConsumer = mockConsumer()
        mockConsumer.setPollException(KafkaException("Poll failed"))

        val simpleConsumer = SimpleConsumer(validConfig(), { mockConsumer}, validator)

        assertThrows<KafkaException> {simpleConsumer.runConsumer()  }

        assertTrue { mockConsumer.closed() }
    }

    @Test
    fun subscribeFailureStillClosesConsumer() {

        val failingConsumer = object : MockConsumer<String, String>(OffsetResetStrategy.EARLIEST) {
            override fun subscribe(topics: MutableCollection<String>) {
                throw RuntimeException("subscribe failed")
            }
        }
        val simpleConsumer = SimpleConsumer(validConfig(), {failingConsumer}, validator)


       val e =  assertThrows<Exception>{
            simpleConsumer.runConsumer()
        }

        assertTrue { failingConsumer.closed()}
        assertTrue{e.message == "subscribe failed" }
    }
    @Test
    fun consumerSkipsInvalidEvent(){
        val eventList = JsonGenerator().generateData(5)
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)

        (eventList.first() as ObjectNode).remove("id")

        val records = toConsumerRecordsList(eventList)
        mockConsumer.queueRecords(*records.toTypedArray())

        val simpleConsumer = SimpleConsumer(validConfig(), { mockConsumer }, validator)

        val logs = captureLogs(SimpleConsumer::class.java.name) {
            simpleConsumer.runConsumer()
        }

        val messages = logs.messages()
        assertTrue(mockConsumer.closed())
        assertTrue(
            messages.any { it.startsWith("Rejected invalid record:") && it.contains("id") },
            "Expected invalid record log, got: $messages",
        )
        assertEquals(4, messages.count { it.startsWith("Received message:") })
    }

    /*
        validates that poll loop is drained, and all messages were seen.
     */
    @Test
    fun pollLoopHappyPath(){
        val data = JsonGenerator().generateData(10)
        val records = toConsumerRecordsList(data)
        val service = RecordingService()
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(*records.toTypedArray())
        val consumer = SimpleConsumer(validConfig(), {mockConsumer}, validator, service)

        val logs = captureLogs(SimpleConsumer::class.java.name) {
            consumer.runPollLoop()
        }
        val messages = logs.messages()

        assertEquals(setOf("some-topic"), mockConsumer.subscription())
        assertEquals(Duration.ofMillis(1000), mockConsumer.lastPollTimeout())
        assertTrue(mockConsumer.closed())
        assertTrue(
            messages.any(){it.contains("this record is valid and has been sent to the service.")}
        )
        assertEquals(service.recordsSentToService.size, 10)

    }

    @Test
    fun `skips invalid finance-events while processing valid records`(){

        //given... a consumer, some valid & invalid mixes
        val data = JsonGenerator().generateData(3)
        (data[0] as ObjectNode).remove("id")
        val records = toConsumerRecordsList(data)
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(*records.toTypedArray())
        val service = RecordingService()
        val simpleConsumer = SimpleConsumer(validConfig(), {mockConsumer}, validator, service)

        simpleConsumer.runPollLoop()
        assertEquals(service.recordsSentToService.size, 2)
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun `WakeupException closes consumer without failing`() {
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        val simpleConsumer = SimpleConsumer(validConfig(), {mockConsumer})
        mockConsumer.schedulePollTask { mockConsumer.wakeup()}

           val logs = captureLogs(SimpleConsumer::class.java.name) {simpleConsumer.runPollLoop()}


        val messages = logs.messages()
        assertTrue{
            messages.any(){message -> message.contains("shutdown")}
        }
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun `poll failure still closes consumer`() {
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.setPollException(KafkaException("Poll failed"))
        val simpleConsumer = SimpleConsumer(validConfig(), {mockConsumer})
        assertThrows<KafkaException>{
            simpleConsumer.runPollLoop()
        }
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun isRetryable(){
       val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        val consumer = SimpleConsumer(validConfig(), {mockConsumer}, validator)
        val exceptions = mapOf(SocketTimeoutException("socket timeout") to true, IOException("something blew up") to false)

        exceptions.forEach { (exception, expected) ->
            val result = consumer.isRetryable(exception)

            assertEquals(expected, result)

        }



    }

    @Test
    fun consumerConfigKeepsOnlyConsumerKeys() {
        val config = consumerConfig(validConfig())
        assertEquals(
            setOf(
                "bootstrap.servers",
                "group.id",
                "key.deserializer",
                "value.deserializer",
                "auto.offset.reset",
                "enable.auto.commit",
            ),
            config.stringPropertyNames(),
        )
        assertFalse(config.containsKey("key.serializer"))
        assertFalse(config.containsKey("value.serializer"))
    }

    @Test
    fun consumerConfigCarriesValuesFromTheSourceProperties() {
        val config = consumerConfig(validConfig())
        assertEquals("localhost:9092", config.requireString("bootstrap.servers"))
        assertEquals("some-group", config.requireString("group.id"))
        assertEquals("latest", config.requireString("auto.offset.reset"))
        assertTrue(config.requireString("key.deserializer").endsWith("StringDeserializer"))
        assertTrue(config.requireString("value.deserializer").endsWith("StringDeserializer"))
    }

    @Test
    fun consumerConfigRejectsBlankGroup() {
        val source = validConfig()
        source.apply { setProperty("group.id", "   ") }
        val result = assertFailsWith<IllegalArgumentException> { consumerConfig(source) }
        assertTrue(result.message!!.contains("group.id"))
    }

    @Test
    fun producerConfigRejectsMissingSerializer() {
        val source = validConfig()
        source.apply { remove("key.serializer") }
        val result = assertFailsWith<IllegalArgumentException> { producerConfig(source) }
        assertTrue(result.message!!.contains("key.serializer"))
    }

    @Test
    fun configLoaderThrowsForMissingResource() {
        assertFailsWith<IllegalStateException> { ConfigLoader.load("does-not-exist.properties") }
    }

    @Test
    fun configLoaderReturnsFreshCopyEachCall() {
        val first = ConfigLoader.load()
        first.setProperty("topic.name", "changed")
        val second = ConfigLoader.load()
        assertEquals("finance-events", second.requireString("topic.name"))
    }
    @Test
    fun `runPollLoop retries on transient failure and succeeds`() {
        val sleeperCalls = mutableListOf<Duration>()
        var attempts = 0
        val service = object : ConsumedMessageService() {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                attempts++
                if (attempts == 1) throw org.apache.kafka.common.errors.TimeoutException("transient failure")
            }
        }
        val rec = ConsumerRecord("some-topic", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service,
            sleeper = { sleeperCalls.add(it) }
        )
        consumer.runPollLoop()
        assertEquals(2, attempts)
        assertEquals(1, sleeperCalls.size)
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun `non-retryable failure routes to service-sendToDlq once`() {
        var attempts = 0
        val service = object : RecordingService() {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                attempts++
                throw IllegalArgumentException("permanent bad data")
            }
        }
        val rec = ConsumerRecord("some-topic", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service, sleeper = { })
        consumer.runPollLoop()
        assertEquals(1, attempts)
        assertEquals(1, service.recordsSentToDLQ.size)
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun `exhausted retries route to service-sendToRetries`() {
        var attempts = 0
        val service = object : RecordingService() {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                attempts++
                throw org.apache.kafka.common.errors.TimeoutException("always fails")
            }
        }
        val rec = ConsumerRecord("some-topic", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service,
            sleeper = { }
        )
        consumer.runPollLoop()
        assertEquals(3, attempts)
        assertEquals(1, service.recordsSentToRetries.size)
        assertTrue(mockConsumer.closed())
    }

    @Test
    fun `duplicate event id is processed once`() {
        val payload = JsonGenerator().generateData(1).first().toString()
        val first = ConsumerRecord("some-topic", 0, 0L, "key1", payload)
        val second = ConsumerRecord("some-topic", 0, 1L, "key1", payload)
        val service = RecordingService()
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(first, second)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service, sleeper = { })
        consumer.runPollLoop()
        assertEquals(1, service.recordsSentToService.size)
    }

    @Test
    fun `open circuit routes to retry without calling downstream`() {
        val breaker = co.newheights.service.CircuitBreaker(failureThreshold = 1, openDuration = java.time.Duration.ofMinutes(1))
        breaker.onFailure()
        val service = RecordingService()
        val rec = ConsumerRecord("some-topic", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(
            validConfig(),
            { mockConsumer },
            validator,
            service,
            sleeper = { },
            breaker = breaker,
        )
        consumer.runPollLoop()
        assertEquals(0, service.recordsSentToService.size)
        assertEquals(1, service.recordsSentToRetries.size)
    }

    @Test
    fun `retry topic sends to dlq after max attempts`() {
        val service = object : RecordingService() {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                throw org.apache.kafka.common.errors.TimeoutException("still failing")
            }
        }
        val rec = ConsumerRecord("some-topic-retries", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        rec.headers().add("x-attempt", "3".toByteArray())
        rec.headers().add("x-original-topic", "some-topic".toByteArray())
        val mockConsumer = MockConsumer<String, String>(OffsetResetStrategy.EARLIEST)
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service, sleeper = { })
        consumer.runRetryPollLoop()
        assertEquals(1, service.recordsSentToDLQ.size)
        assertEquals(0, service.recordsSentToRetries.size)
    }

    @Test
    fun `retry send failure does not commit offsets`() {
        val service = object : ConsumedMessageService() {
            override fun doSomething(record: ConsumerRecord<String, String>) {
                throw org.apache.kafka.common.errors.TimeoutException("always fails")
            }
            override fun sendToRetry(record: ConsumerRecord<String, String>, reason: Throwable) {
                throw RuntimeException("broker unavailable")
            }
        }
        val rec = ConsumerRecord("some-topic", 0, 0L, "key1", JsonGenerator().generateData(1).first().toString())
        var committed = false
        val mockConsumer = object : MockConsumer<String, String>(OffsetResetStrategy.EARLIEST) {
            override fun commitSync(offsets: MutableMap<TopicPartition, org.apache.kafka.clients.consumer.OffsetAndMetadata>) {
                committed = true
                super.commitSync(offsets)
            }
        }
        mockConsumer.queueRecords(rec)
        val consumer = SimpleConsumer(validConfig(), { mockConsumer }, validator, service, sleeper = { })
        assertFailsWith<RuntimeException> { consumer.runPollLoop() }
        assertFalse(committed)
        assertTrue(mockConsumer.closed())
    }
}

