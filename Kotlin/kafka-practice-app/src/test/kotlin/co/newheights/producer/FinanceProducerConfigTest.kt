package co.newheights.producer

import co.newheights.config.producerConfig
import co.newheights.config.requireString
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FinanceProducerConfigTest {

    private fun fixture() = Properties().apply {
        setProperty("bootstrap.servers", "broker:9092")
        setProperty("topic.name", "some-topic")
        setProperty("group.id", "some-group")
        setProperty("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("auto.offset.reset", "latest")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
    }

    @Test
    fun `producer config keeps only producer keys`() {
        val config = producerConfig(fixture())

        assertEquals(
            setOf("bootstrap.servers", "topic.name", "key.serializer", "value.serializer"),
            config.stringPropertyNames(),
        )
        assertFalse(config.containsKey("group.id"))
        assertFalse(config.containsKey("auto.offset.reset"))
        assertFalse(config.containsKey("key.deserializer"))
        assertFalse(config.containsKey("value.deserializer"))
    }

    @Test
    fun `producer config carries values from the source properties`() {
        val config = producerConfig(fixture())

        assertEquals("broker:9092", config.requireString("bootstrap.servers"))
        assertEquals("some-topic", config.requireString("topic.name"))
        assertTrue(config.requireString("key.serializer").endsWith("StringSerializer"))
        assertTrue(config.requireString("value.serializer").endsWith("StringSerializer"))
    }

    @Test
    fun `missing required key fails loudly`() {
        assertFailsWith<IllegalArgumentException> { producerConfig(Properties()) }
    }
}
