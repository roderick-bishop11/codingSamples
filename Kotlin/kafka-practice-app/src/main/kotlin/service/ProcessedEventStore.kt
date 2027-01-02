package co.newheights.service

interface ProcessedEventStore {
    fun alreadyProcessed(id: String): Boolean
    fun markProcessed(id: String)
}

class InMemoryProcessedEventStore : ProcessedEventStore {
    private val seen = mutableSetOf<String>()

    @Synchronized
    override fun alreadyProcessed(id: String): Boolean = id in seen

    @Synchronized
    override fun markProcessed(id: String) {
        seen += id
    }
}
