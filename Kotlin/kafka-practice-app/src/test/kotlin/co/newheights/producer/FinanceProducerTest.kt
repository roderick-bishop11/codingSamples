package co.newheights.producer

import co.newheights.captureLogs
import co.newheights.messages
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.apache.kafka.clients.producer.MockProducer
import org.apache.kafka.common.serialization.StringSerializer
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ch.qos.logback.classic.Level

class FinanceProducerTest {

    private val mapper = ObjectMapper()

    private fun validConfig() = Properties().apply {
        setProperty("bootstrap.servers", "localhost:9092")
        setProperty("topic.name", "finance-events")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
    }

    private fun mockProducer(autoComplete: Boolean = true) =
        MockProducer<String, String>(autoComplete, StringSerializer(), StringSerializer())

    private fun payload(businessId: Long = 123L, name: String = "Acme Corp"): JsonNode =
        mapper.createObjectNode()
            .put("business_id", businessId)
            .put("name", name)

    @Test
    fun sendsPayloadUsingBusinessIdAsKey() {
        val mockProducer = mockProducer()
        val testProducer = FinanceProducer(config = validConfig()) { mockProducer }
        val payload = payload(42L)

        testProducer.send(listOf(payload))

        val record = mockProducer.history().single()

        assertTrue { record.topic() == "finance-events" }
        assertTrue { record.key() == "42" }
        assertTrue { record.value() == payload.toString() }
    }

    @Test
    fun sendsAllPayloads() {
        val mockProducer = mockProducer()
        val testProducer = FinanceProducer(config = validConfig()) { mockProducer }
        val payloads = listOf(payload(1L, "Something, LLC"), payload(12345L, "another Something corp"))

        testProducer.send(payloads)

        assertTrue {mockProducer.history().size == 2}
        assertTrue {mockProducer.history().map { it.key() } == listOf("1", "12345") }
    }

    @Test
    fun closeClosesUnderlyingProducer() {

        val mockProducer = mockProducer()
        val producer = FinanceProducer(config = validConfig()) { mockProducer }

        producer.close()

        assertTrue {mockProducer.closed()}
    }

    @Test
    fun sendFailureIsLogged() {
        val mockProducer = mockProducer(autoComplete = false)
        val testProducer = FinanceProducer(config = validConfig()) { mockProducer }
        val payload = payload(businessId = 7L, "Evil corp")

        val logs = captureLogs(FinanceProducer::class.java.name) {
                testProducer.send(listOf(payload))
                mockProducer.errorNext(RuntimeException("send failed"))
           }
        val event = logs.single()

        assertEquals(Level.ERROR, event.level)
        assertTrue { logs.messages().any(){ it.contains("Failed to send key=7")} }

    }

    @Test
    fun sendSuccessIsLogged() {
        val mockProducer = mockProducer(autoComplete = true)
        val producer = FinanceProducer(config = validConfig()) { mockProducer }
        val payload = payload(businessId = 9L)


        val logs = captureLogs(FinanceProducer::class.java.name) {
              producer.send(listOf(payload))
           }

        assertTrue { logs.messages().any {it.contains("Sent key=9")}}
        assertContains(logs.messages().single(),"finance-events[0]@0" )

    }
}
