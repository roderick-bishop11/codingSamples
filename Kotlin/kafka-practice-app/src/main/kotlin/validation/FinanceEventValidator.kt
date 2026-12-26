package co.newheights.validation

import co.newheights.config.JsonMapper
import co.newheights.models.EventType
import co.newheights.models.FinanceEvent
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper


sealed interface ValidationResult {
    data class Valid(val event: FinanceEvent): ValidationResult
    data class Invalid(val reasons: List<String>) : ValidationResult
}

class FinanceEventValidator(
    private val objectMapper: ObjectMapper = JsonMapper.shared
) {

    fun validate(rawValue: String): ValidationResult {
        val event = try {
            objectMapper.readValue(rawValue, FinanceEvent::class.java)
        } catch (e: JsonProcessingException) {
            return ValidationResult.Invalid(
                listOf("Invalid FinanceEvent JSON: ${e.originalMessage}")
            )
        }

        val reasons = buildList {
            when (event.eventType) {
                EventType.FILING -> {
                    if (event.formNumber.isNullOrBlank()) {
                        add("eventType FILING requires form_number")
                    }
                    if (event.price != null) {
                        add("eventType FILING must not have price")
                    }
                }
                EventType.OPEN, EventType.CLOSE, EventType.IPO -> {
                    if (event.price == null) {
                        add("eventType ${event.eventType} requires price")
                    }
                    if (event.formNumber != null) {
                        add("eventType ${event.eventType} must not have form_number")
                    }
                }
                EventType.VOTE, EventType.ANNOUNCEMENT, EventType.ALERT -> {
                    if (event.price != null) {
                        add("eventType ${event.eventType} must not have price")
                    }
                    if (event.formNumber != null) {
                        add("eventType ${event.eventType} must not have form_number")
                    }
                }
            }

            if (event.eventType != EventType.FILING && event.ticker.isNullOrBlank()) {
                add("eventType ${event.eventType} requires ticker")
            }

            val contents = runCatching { objectMapper.readTree(event.contents) }.getOrNull()
            if (contents == null || !contents.isObject) {
                add("contents must be a valid JSON object string")
            }
        }

        return if (reasons.isEmpty()) {
            ValidationResult.Valid(event)
        } else {
            ValidationResult.Invalid(reasons)
        }
    }
}
