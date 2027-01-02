package co.newheights

import co.newheights.config.ConfigLoader
import co.newheights.config.requireString
import co.newheights.consumer.SimpleConsumer
import co.newheights.generator.JsonGenerator
import co.newheights.producer.FinanceProducer
import org.slf4j.LoggerFactory


fun main() {
    val log = LoggerFactory.getLogger("main logger")
    val generator = JsonGenerator()
    val config = ConfigLoader.load()
    val topicName = config.requireString("topic.name")
    val consumerGroup = config.requireString("group.id")

    FinanceProducer().use { producer ->
        log.info("Starting producer and sending to $topicName")
        producer.send(generator.generateData(25))
    }

    log.info("producer has finished. Beginning to consume from $topicName with $consumerGroup consumer group")
    SimpleConsumer(config).use { consumer ->
        consumer.runPollLoop()
        consumer.runRetryPollLoop()
    }
    log.info("Consumer has finished.")
}
