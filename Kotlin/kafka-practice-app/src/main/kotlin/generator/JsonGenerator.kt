package co.newheights.generator

import co.newheights.models.EventType
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.File
import kotlin.random.Random

class JsonGenerator(private val mapper: ObjectMapper = ObjectMapper()) {

    val fileName = "data.json"

    fun generateData(size: Int): List<JsonNode> =
        List(size) { generateOne() }

    private fun generateOne(): JsonNode {
        val eventType = EventType.entries.random()
        // No ticker => only FILING is allowed; every other type requires a ticker.
        val ticker = if (eventType == EventType.FILING && Random.nextDouble() < 0.3) null else TICKERS.random()
        val formNumber = if (eventType == EventType.FILING) FORM_NUMBERS.random() else null
        val price = if (eventType in PRICED_TYPES) randomPrice() else null

        return mapper.createObjectNode().apply {
            put("eventType", eventType.name)
            put("timestamp", System.currentTimeMillis() - Random.nextLong(0, DAY_MS))
            put("id", Random.nextLong(1_000_000, 9_999_999_999))
            put("name", NAMES.random())
            if (ticker != null) put("ticker", ticker) else putNull("ticker")
            put("business_id", Random.nextLong(1_000, 9_999_999))
            if (formNumber != null) put("form_number", formNumber) else putNull("form_number")
            if (price != null) put("price", price) else putNull("price")
            put("contents", mapper.writeValueAsString(contentsFor(eventType)))
        }
    }

    private fun contentsFor(eventType: EventType): JsonNode =
        mapper.createObjectNode().apply {
            when (eventType) {
                EventType.FILING -> {
                    put("status", listOf("FILED", "AMENDED", "LATE").random())
                    put("link", "https://www.sec.gov/Archives/edgar/data/${Random.nextLong(1000, 9999999)}/${FILINGS.random()}.txt")
                }
                EventType.OPEN, EventType.CLOSE -> {
                    put("exchange", EXCHANGES.random())
                    put("volume", Random.nextLong(10_000, 10_000_000))
                }
                EventType.VOTE -> {
                    put("resolution", RESOLUTIONS.random())
                    put("votesFor", Random.nextInt(0, 5_000))
                    put("votesAgainst", Random.nextInt(0, 5_000))
                }
                EventType.ANNOUNCEMENT -> {
                    put("headline", HEADLINES.random())
                    put("source", listOf("PR", "SEC", "PRESS").random())
                }
                EventType.ALERT -> {
                    put("severity", SEVERITIES.random())
                    put("message", ALERT_MESSAGES.random())
                }
                EventType.IPO -> {
                    put("exchange", EXCHANGES.random())
                    put("sharesOffered", Random.nextLong(1_000_000, 50_000_000))
                    put("underwriter", UNDERWRITERS.random())
                }
            }
        }

    private fun randomPrice(): Double =
        Random.nextInt(100, 90_000) / 100.0

    private companion object {
        const val DAY_MS = 86_400_000L

        // Event types that carry a (required) price.
        val PRICED_TYPES = setOf(EventType.OPEN, EventType.CLOSE, EventType.IPO)

        val UNDERWRITERS = listOf(
            "Goldman Sachs",
            "Morgan Stanley",
            "J.P. Morgan",
            "Citi",
            "Bank of America Securities",
        )

        val NAMES = listOf(
            "Nameless Corp, Inc",
            "Acme Dynamics Ltd",
            "Globex Systems",
            "Umbrella Holdings",
            "Stark Industries",
            "Wayne Enterprises",
            "Cyberdyne Robotics",
            "Soylent Foods",
        )

        val TICKERS = listOf("\$NMLS", "\$ACME", "\$GLBX", "\$UMBR", "\$STRK", "\$WYNE")

        val FORM_NUMBERS = listOf("10Q", "10K", "8K", "4", "DEF 14A")

        val FILINGS = listOf("000110465924", "000155837023", "000095017023", "000119312523")

        val EXCHANGES = listOf("NASDAQ", "NYSE", "AMEX")

        val RESOLUTIONS = listOf(
            "APPROVE_EXEC_COMP",
            "ELECT_BOARD",
            "APPROVE_MERGER",
            "SAY_ON_PAY",
        )

        val HEADLINES = listOf(
            "Q3 results beat expectations",
            "Company announces new product line",
            "Leadership team expands with two senior hires",
            "Strategic partnership signed with industry leader",
        )

        val SEVERITIES = listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")

        val ALERT_MESSAGES = listOf(
            "Unusual options activity detected",
            "Trading halted pending news",
            "Large block trade executed",
            "Short interest spiked 40%",
        )
    }
}
