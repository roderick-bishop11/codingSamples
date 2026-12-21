package co.newheights

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

/**
 * Captures log events emitted while [block] runs so tests can assert on log output.
 *
 * Example:
 * val events = captureLogs(SimpleConsumer::class.java.name) {
 *     consumer.runConsumer()
 * }
 * assertTrue(events.messages().any { it.contains("Consuming 0 records.") })
 */
fun captureLogs(loggerName: String, block: () -> Unit): List<ILoggingEvent> {
    val logger = LoggerFactory.getLogger(loggerName) as Logger
    val appender = ListAppender<ILoggingEvent>().apply { start() }
    logger.addAppender(appender)
    try {
        block()
    } finally {
        logger.detachAppender(appender)
        appender.stop()
    }
    return appender.list.toList()
}

fun List<ILoggingEvent>.messages(): List<String> = map { it.formattedMessage }
