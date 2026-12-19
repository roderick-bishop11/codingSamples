package co.newheights.generator

import com.fasterxml.jackson.databind.ObjectMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JsonGeneratorTest {

    private val generator = JsonGenerator()
    private val mapper = ObjectMapper()

    @Test
    fun `generateData returns requested size`() {
        assertEquals(25, generator.generateData(25).size)
        assertEquals(0, generator.generateData(0).size)
    }

    @Test
    fun `every payload has required name and business_id`() {
        generator.generateData(200).forEach { node ->
            assertTrue(node.get("name").isTextual && node.get("name").asText().isNotBlank(), "name required: $node")
            assertTrue(node.get("business_id").isNumber, "business_id required: $node")
        }
    }

    @Test
    fun `conditional fields follow eventType rules`() {
        generator.generateData(500).forEach { node ->
            val type = node.get("eventType").asText()
            val formNumber = node.get("form_number")
            val price = node.get("price")
            when (type) {
                "FILING" -> {
                    assertTrue(formNumber.isTextual, "FILING needs form_number: $node")
                    assertTrue(price.isNull, "FILING must not have price: $node")
                }
                "OPEN", "CLOSE", "IPO" -> {
                    assertTrue(price.isNumber, "$type needs price: $node")
                    assertTrue(formNumber.isNull, "$type must not have form_number: $node")
                }
                else -> {
                    assertTrue(price.isNull, "$type must not have price: $node")
                    assertTrue(formNumber.isNull, "$type must not have form_number: $node")
                }
            }
        }
    }

    @Test
    fun `no ticker means FILING only`() {
        generator.generateData(1000).forEach { node ->
            if (node.get("ticker").isNull) {
                assertEquals("FILING", node.get("eventType").asText(), "ticker-less payload must be FILING: $node")
            }
            if (node.get("eventType").asText() != "FILING") {
                assertTrue(node.get("ticker").isTextual, "non-FILING must have a ticker: $node")
            }
        }
    }

    @Test
    fun `contents is a parseable JSON string`() {
        generator.generateData(100).forEach { node ->
            val contents = node.get("contents")
            assertTrue(contents.isTextual, "contents must be a string: $node")
            val parsed = mapper.readTree(contents.asText())
            assertTrue(parsed.isObject, "contents must parse to a JSON object: $contents")
            assertNotNull(parsed, "contents must parse: $contents")
        }
    }

    @Test
    fun `mix contains multiple event types`() {
        val types = generator.generateData(200).map { it.get("eventType").asText() }.toSet()
        assertTrue(types.size >= 3, "expected a random mix, got: $types")
    }
}
