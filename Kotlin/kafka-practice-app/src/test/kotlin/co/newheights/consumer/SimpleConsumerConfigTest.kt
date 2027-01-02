package co.newheights.consumer

import co.newheights.config.ConfigLoader
import co.newheights.config.consumerConfig
import co.newheights.config.requireString
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimpleConsumerConfigTest {

    private fun fixture() = Properties().apply {
        setProperty("bootstrap.servers", "broker:9092")
        setProperty("topic.name", "some-topic")
        setProperty("group.id", "some-group")
        setProperty("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("auto.offset.reset", "latest")
        setProperty("enable.auto.commit", "false")
        setProperty("idle.polls.max", "5")
        setProperty("retries.max", "3")
        setProperty("key.serializer", "org.apache.kafka.common.serialization.StringSerializer")
        setProperty("value.serializer", "org.apache.kafka.common.serialization.StringSerializer")
    }

    @Test
    fun `consumer config keeps only consumer keys`() {
        val config = consumerConfig(fixture())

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
        assertFalse(config.containsKey("topic.name"))
        assertFalse(config.containsKey("idle.polls.max"))
        assertFalse(config.containsKey("retries.max"))
    }

    @Test
    fun `consumer config carries values from the source properties`() {
        val config = consumerConfig(fixture())

        assertEquals("broker:9092", config.requireString("bootstrap.servers"))
        assertEquals("some-group", config.requireString("group.id"))
        assertEquals("latest", config.requireString("auto.offset.reset"))
        assertTrue(config.requireString("key.deserializer").endsWith("StringDeserializer"))
        assertTrue(config.requireString("value.deserializer").endsWith("StringDeserializer"))
    }

    @Test
    fun `consumer uses the topic from its config`() {
        assertEquals("some-topic", SimpleConsumer(fixture()).name)
    }

    @Test
    fun `missing required key fails loudly`() {
        assertFailsWith<IllegalArgumentException> { consumerConfig(Properties()) }
    }

    @Test
    fun `classpath config file is loadable`() {
        val config = ConfigLoader.load()

        assertTrue(config.requireString("bootstrap.servers").isNotBlank())
        assertTrue(config.requireString("topic.name").isNotBlank())
        assertTrue(config.requireString("topic.retries.name").isNotBlank())
        assertTrue(config.requireString("topic.dlq.name").isNotBlank())
    }
}
