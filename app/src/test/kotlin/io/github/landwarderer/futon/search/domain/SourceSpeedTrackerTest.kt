package io.github.landwarderer.futon.search.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceSpeedTrackerTest {

	@Test
	fun fasterHealthySourcesRankAheadOfSlowerAndFailingSources() {
		var now = 10_000L
		val tracker = SourceSpeedTracker(clockMillis = { now })

		tracker.recordSuccess("FAST_MIHON", 180L)
		tracker.recordSuccess("FAST_MIHON", 210L)
		tracker.recordSuccess("SLOW_BUILTIN", 4_200L)
		tracker.recordFailure("FLAKY_SOURCE", 12_000L)

		assertTrue(tracker.priorityScore("FAST_MIHON") < tracker.priorityScore("UNKNOWN_SOURCE"))
		assertTrue(tracker.priorityScore("UNKNOWN_SOURCE") < tracker.priorityScore("SLOW_BUILTIN"))
		assertTrue(tracker.priorityScore("SLOW_BUILTIN") < tracker.priorityScore("FLAKY_SOURCE"))
	}

	@Test
	fun circuitBreakerDeprioritizesAfterRepeatedFailuresAndRecoversAfterCooldownOrSuccess() {
		var now = 10_000L
		val tracker = SourceSpeedTracker(clockMillis = { now })

		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		assertFalse(tracker.isCircuitDeprioritized("DEAD_SOURCE"))

		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		assertTrue(tracker.isCircuitDeprioritized("DEAD_SOURCE"))

		// After cooldown expires, source is eligible to be probed normally again
		now += SourceSpeedTracker.FAILURE_COOLDOWN_MS + 1L
		assertFalse(tracker.isCircuitDeprioritized("DEAD_SOURCE"))

		// Recording a success immediately resets failure streak
		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		tracker.recordFailure("DEAD_SOURCE", 12_000L)
		assertTrue(tracker.isCircuitDeprioritized("DEAD_SOURCE"))

		tracker.recordSuccess("DEAD_SOURCE", 300L)
		assertFalse(tracker.isCircuitDeprioritized("DEAD_SOURCE"))
	}
}
