package co.newheights.models

import com.fasterxml.jackson.annotation.JsonProperty

data class FinanceEvent(
    @JsonProperty("eventType")
    val eventType: EventType,
    val timestamp: Long,
    val id: Long,
    val name: String,
    val ticker: String? = null,
    val businessId: Long,
    val formNumber: String? = null,
    val price: Double? = null,
    val contents: String,
)
