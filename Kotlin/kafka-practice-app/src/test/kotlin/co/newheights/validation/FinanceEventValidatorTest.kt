package co.newheights.validation

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FinanceEventValidatorTest {

    private val mapper = ObjectMapper()
    private val validator = FinanceEventValidator()

    private fun validPayload(configure: ObjectNode.() -> Unit = {}): String {
        val node = mapper.readTree(
            """
            {
              "eventType": "OPEN",
              "timestamp": 1700000000000,
              "id": 123,
              "name": "Acme Corp",
              "ticker": "ACME",
              "business_id": 42,
              "form_number": null,
              "price": 10.5,
              "contents": "{}"
            }
            """.trimIndent()
        ) as ObjectNode
        node.apply(configure)
        return node.toString()
    }

    @Test
    fun `valid payload is accepted`() {
        val result = validator.validate(validPayload())

        val valid = assertIs<ValidationResult.Valid>(result)
        assertEquals(123L, valid.event.id)
    }

    @Test
    fun `malformed JSON is rejected`() {
        val result = validator.validate("{ a bad string")

        assertIs<ValidationResult.Invalid>(result)
        assertTrue { result.reasons.size == 1 }
        assertTrue { result.reasons.first().startsWith("Invalid FinanceEvent JSON:") }
    }

    @Test
    fun `missing required field is rejected`() {
        val payload = validPayload {
            remove("id")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertTrue { result.reasons.size == 1 }
        assertTrue { result.reasons.first().contains("id") }
    }

    @Test
    fun `wrong field type is rejected`() {
        val payload = validPayload {
            put("id", "someStringValue")
        }
        val result = validator.validate(payload)

        val invalid = assertIs<ValidationResult.Invalid>(result)
        assertContains(invalid.reasons.first(), "Cannot deserialize value of type `long`")
    }

    @Test
    fun `valid payloads across event types are accepted`() {
        val payloads = listOf(
            validPayload {
                put("eventType", "FILING")
                put("form_number", "10Q")
                putNull("price")
            },
            validPayload {
                put("eventType", "VOTE")
                putNull("form_number")
                putNull("price")
            },
            validPayload {
                put("eventType", "IPO")
                putNull("form_number")
            },
        )

        payloads.forEach { payload ->
            assertIs<ValidationResult.Valid>(validator.validate(payload))
        }
    }

    @Test
    fun `unknown eventType is rejected`() {
        val payload = validPayload {
            put("eventType", "NON_EVENT_TYPE")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertContains(result.reasons.first(), "Invalid FinanceEvent JSON")
    }

    @Test
    fun `FILING without form_number is rejected`() {
        val payload = validPayload {
            put("eventType", "FILING")
            putNull("form_number")
            putNull("price")
        }
        val result = validator.validate(payload)

        val invalid = assertIs<ValidationResult.Invalid>(result)
        assertEquals(1, invalid.reasons.size)
        assertContains(invalid.reasons.single(), "eventType FILING requires form_number")
    }

    @Test
    fun `FILING must not carry a price`() {
        val payload = validPayload {
            put("eventType", "FILING")
            put("form_number", "10Q")
            put("price", "12.41")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertContains(result.reasons.first(), "eventType FILING must not have price")
    }

    @Test
    fun `OPEN requires a price`() {
        val payload = validPayload {
            put("eventType", "OPEN")
            putNull("price")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertContains(result.reasons.first(), "eventType OPEN requires price")
    }

    @Test
    fun `non-priced event with a price is rejected`() {
        val payload = validPayload {
            put("eventType", "VOTE")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertContains(result.reasons.first(), "eventType VOTE must not have price")
    }

    @Test
    fun `non-FILING without a ticker is rejected`() {
        val payload = validPayload {
            put("eventType", "CLOSE")
            putNull("ticker")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertContains(result.reasons.first(), "eventType CLOSE requires ticker")
    }

    @Test
    fun `multiple rule violations are all reported`() {
        val payload = validPayload {
            put("eventType", "OPEN")
            putNull("price")
            put("form_number", "10Q")
        }
        val result = validator.validate(payload)

        assertIs<ValidationResult.Invalid>(result)
        assertTrue { result.reasons.size == 2 }
        assertTrue { result.reasons.first().contains("eventType OPEN requires price") }
        assertTrue { result.reasons.last().contains("eventType OPEN must not have form_number") }
    }
}
