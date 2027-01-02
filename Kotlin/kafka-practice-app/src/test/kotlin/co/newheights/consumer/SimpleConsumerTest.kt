package co.newheights.consumer

import co.newheights.captureLogs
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
import kotlin.test.assertTrue

class RecordingService: ConsumedMessageService(){
    val recordsSentToService = mutableListOf<ConsumerRecord<String, String>>()

    override fun doSomething(record: ConsumerRecord<String, String>){
        //simple counter for testing
        recordsSentToService+=record
        super.doSomething(record)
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
        setProperty("idle.polls.max", "2")
        setProperty("retries.backoff.min", "1")
        setProperty("retries.backoff.max", "3")
        setProperty("retries.max", "3")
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
}

