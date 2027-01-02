package co.newheights.config

import java.util.Properties

object ConfigLoader {

    private const val DEFAULT_RESOURCE = "default.properties"

    fun load(resourceName: String = DEFAULT_RESOURCE): Properties {
        val stream = ConfigLoader::class.java.classLoader.getResourceAsStream(resourceName)
            ?: throw IllegalStateException("Configuration resource '$resourceName' not found on classpath")

        return Properties().apply {
            stream.use { load(it) }
        }
    }
}

fun Properties.requireString(key: String): String {
    val value = getProperty(key)
    require(!value.isNullOrBlank()) { "Missing required configuration key: $key" }
    return value
}

private val CONSUMER_CLIENT_KEYS = listOf(
    "bootstrap.servers",
    "group.id",
    "key.deserializer",
    "value.deserializer",
    "auto.offset.reset",
    "enable.auto.commit",
)

private val PRODUCER_CLIENT_KEYS = listOf(
    "bootstrap.servers",
    "key.serializer",
    "value.serializer",
)

private val PRODUCER_KEYS = listOf(
    "bootstrap.servers",
    "topic.name",
    "key.serializer",
    "value.serializer",
)

private val REQUIRED_CONSUMER_KEYS = listOf(
    "bootstrap.servers",
    "group.id",
    "key.deserializer",
    "value.deserializer",
)

private val REQUIRED_PRODUCER_KEYS = listOf(
    "bootstrap.servers",
    "topic.name",
    "key.serializer",
    "value.serializer",
)

fun consumerConfig(source: Properties = ConfigLoader.load()): Properties {
    val config = filterKeys(source, CONSUMER_CLIENT_KEYS)
    REQUIRED_CONSUMER_KEYS.forEach(config::requireString)
    return config
}

fun producerClientConfig(source: Properties = ConfigLoader.load()): Properties {
    val config = filterKeys(source, PRODUCER_CLIENT_KEYS)
    listOf("bootstrap.servers", "key.serializer", "value.serializer").forEach(config::requireString)
    return config
}

fun producerConfig(source: Properties = ConfigLoader.load()): Properties {
    val config = filterKeys(source, PRODUCER_KEYS)
    REQUIRED_PRODUCER_KEYS.forEach(config::requireString)
    return config
}

private fun filterKeys(source: Properties, keys: List<String>): Properties =
    Properties().apply {
        keys.forEach { key ->
            source.getProperty(key)?.let { setProperty(key, it) }
        }
    }
