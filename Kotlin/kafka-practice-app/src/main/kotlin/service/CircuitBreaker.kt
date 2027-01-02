package co.newheights.service

import java.time.Duration

class CircuitOpenException : RuntimeException("circuit open")

class CircuitBreaker(
    private val failureThreshold: Int = 5,
    private val openDuration: Duration = Duration.ofSeconds(10),
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    enum class State { CLOSED, OPEN, HALF_OPEN }

    var state: State = State.CLOSED
        private set

    private var consecutiveFailures = 0
    private var openedAt = 0L
    private var probeInFlight = false

    @Synchronized
    fun allowRequest(): Boolean {
        return when (state) {
            State.CLOSED -> true
            State.OPEN -> {
                if (clock() - openedAt >= openDuration.toMillis()) {
                    state = State.HALF_OPEN
                    probeInFlight = true
                    true
                } else {
                    false
                }
            }
            State.HALF_OPEN -> {
                if (probeInFlight) {
                    false
                } else {
                    probeInFlight = true
                    true
                }
            }
        }
    }

    @Synchronized
    fun onSuccess() {
        consecutiveFailures = 0
        probeInFlight = false
        state = State.CLOSED
    }

    @Synchronized
    fun onFailure() {
        when (state) {
            State.HALF_OPEN -> trip()
            State.CLOSED -> {
                consecutiveFailures++
                if (consecutiveFailures >= failureThreshold) trip()
            }
            State.OPEN -> {}
        }
    }

    private fun trip() {
        state = State.OPEN
        openedAt = clock()
        consecutiveFailures = 0
        probeInFlight = false
    }
}
