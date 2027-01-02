package co.newheights.service

import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.producer.MockProducer
import org.apache.kafka.common.serialization.StringSerializer
import java.nio.charset.StandardCharsets
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConsumedMessageServiceTest {

    private fun config() = Properties().apply {
        setProperty("bootstrap.servers", "localhost:9092")
        setProperty("topic.retries.name", "custom-retries")
        setProperty("topic.dlq.name", "custom-dlq")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
    }

    private fun mockProducer() =
        MockProducer(true, StringSerializer(), StringSerializer())

    private fun sourceRecord() =
        ConsumerRecord("finance-events", 2, 17L, "biz-1", """{"id":99}""")

    private fun header(record: org.apache.kafka.clients.producer.ProducerRecord<String, String>, name: String) =
        record.headers().lastHeader(name).value().toString(StandardCharsets.UTF_8)

    @Test
    fun `retry send keeps the source topic in headers and lets the key choose the partition`() {
        val producer = mockProducer()
        val service = ConsumedMessageService(config()) { producer }
        val source = sourceRecord()

        service.sendToRetry(source, RuntimeException("broker timeout"))

        val sent = producer.history().single()
        assertEquals("custom-retries", sent.topic())
        assertNull(sent.partition())
        assertEquals("finance-events", header(sent, "x-original-topic"))
        assertEquals("2", header(sent, "x-original-partition"))
        assertEquals("17", header(sent, "x-original-offset"))
        assertEquals(source.timestamp().toString(), header(sent, "x-original-timestamp"))
        assertEquals("1", header(sent, "x-attempt"))
        assertEquals("broker timeout", header(sent, "x-failure-message"))
    }

    @Test
    fun `retry send does not npe when the exception has no message`() {
        val producer = mockProducer()
        val service = ConsumedMessageService(config()) { producer }

        service.sendToRetry(sourceRecord(), RuntimeException())

        val sent = producer.history().single()
        assertEquals("RuntimeException", header(sent, "x-failure-message"))
    }

    @Test
    fun `dlq send waits for the broker and writes origin headers`() {
        val producer = mockProducer()
        val service = ConsumedMessageService(config()) { producer }

        service.sendToDlq(sourceRecord(), "invalid payload")
        service.flush()

        val sent = producer.history().single()
        assertEquals("custom-dlq", sent.topic())
        assertNull(sent.partition())
        assertEquals("finance-events", header(sent, "x-original-topic"))
        assertTrue(producer.flushed())
    }
}
