package co.newheights.service

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CircuitBreakerTest {

    @Test
    fun `starts closed and opens after consecutive failures`() {
        val breaker = CircuitBreaker(failureThreshold = 2, openDuration = Duration.ofSeconds(10))

        assertEquals(CircuitBreaker.State.CLOSED, breaker.state)
        assertTrue(breaker.allowRequest())
        breaker.onFailure()
        assertEquals(CircuitBreaker.State.CLOSED, breaker.state)
        breaker.onFailure()
        assertEquals(CircuitBreaker.State.OPEN, breaker.state)
        assertFalse(breaker.allowRequest())
    }

    @Test
    fun `success resets consecutive failures`() {
        val breaker = CircuitBreaker(failureThreshold = 2, openDuration = Duration.ofSeconds(10))
        breaker.onFailure()
        breaker.onSuccess()
        breaker.onFailure()
        assertEquals(CircuitBreaker.State.CLOSED, breaker.state)
    }

    @Test
    fun `open moves to half-open after the wait and closes on probe success`() {
        var now = 0L
        val breaker = CircuitBreaker(
            failureThreshold = 1,
            openDuration = Duration.ofMillis(100),
            clock = { now },
        )
        breaker.onFailure()
        assertEquals(CircuitBreaker.State.OPEN, breaker.state)
        assertFalse(breaker.allowRequest())

        now = 100
        assertTrue(breaker.allowRequest())
        assertEquals(CircuitBreaker.State.HALF_OPEN, breaker.state)
        assertFalse(breaker.allowRequest())

        breaker.onSuccess()
        assertEquals(CircuitBreaker.State.CLOSED, breaker.state)
        assertTrue(breaker.allowRequest())
    }

    @Test
    fun `half-open probe failure reopens the circuit`() {
        var now = 0L
        val breaker = CircuitBreaker(
            failureThreshold = 1,
            openDuration = Duration.ofMillis(50),
            clock = { now },
        )
        breaker.onFailure()
        now = 50
        assertTrue(breaker.allowRequest())
        breaker.onFailure()
        assertEquals(CircuitBreaker.State.OPEN, breaker.state)
        assertFalse(breaker.allowRequest())
    }
}
