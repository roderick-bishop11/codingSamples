package co.newheights.service

import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.LoggerFactory

class ConsumedMessageService {

    private val log = LoggerFactory.getLogger(ConsumedMessageService::class.java)

    fun doSomething(record: ConsumerRecord<String, String>) {

        log.info("something has been done! ")
    }
}