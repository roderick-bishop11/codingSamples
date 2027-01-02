package co.newheights.consumer

import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackoffJitterTest {

    private fun consumer() = SimpleConsumer(
        PropertiesFixture.valid(),
        sleeper = {},
        random = Random(1),
    )

    @Test
    fun `full jitter stays between zero and the capped backoff`() {
        val consumer = consumer()
        val backoff = Duration.ofMillis(200)
        val random = Random(42)
        repeat(50) {
            val sleep = consumer.fullJitter(backoff, random)
            assertTrue(sleep.toMillis() in 0..200, "got ${sleep.toMillis()}")
        }
    }

    @Test
    fun `retry sleeps use jitter from the injected random`() {
        val sleeps = mutableListOf<Duration>()
        val consumer = SimpleConsumer(
            PropertiesFixture.valid(),
            sleeper = { sleeps += it },
            random = Random(7),
        )
        var attempts = 0
        try {
            consumer.withRetry(
                maxAttempts = 3,
                initialBackoff = Duration.ofMillis(100),
                maxBackoff = Duration.ofMillis(400),
                sleeper = { sleeps += it },
                random = Random(7),
            ) {
                attempts++
                throw java.net.SocketTimeoutException("nope")
            }
        } catch (_: java.net.SocketTimeoutException) {
        }

        assertEquals(3, attempts)
        assertEquals(2, sleeps.size)
        assertTrue(sleeps[0].toMillis() in 0..100)
        assertTrue(sleeps[1].toMillis() in 0..200)
    }
}

private object PropertiesFixture {
    fun valid() = java.util.Properties().apply {
        setProperty("bootstrap.servers", "localhost:9092")
        setProperty("topic.name", "some-topic")
        setProperty("group.id", "some-group")
        setProperty("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
        setProperty("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer")
    }
}
