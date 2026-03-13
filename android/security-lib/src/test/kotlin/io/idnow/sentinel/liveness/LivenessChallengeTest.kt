package io.idnow.sentinel.liveness

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class LivenessChallengeTest {

    @Test
    fun `randomChallenges returns exactly 2 challenges`() {
        val challenges = LivenessChallenge.randomChallenges()
        assertEquals(2, challenges.size)
    }

    @Test
    fun `randomChallenges challenges are valid ChallengeTypes`() {
        val challenges = LivenessChallenge.randomChallenges()
        challenges.forEach { assertTrue(it in ChallengeType.values()) }
    }

    @Test
    fun `randomChallenges produces varied output over many calls`() {
        // Run 50 times — all results identical would be astronomically unlikely
        val results = (1..50).map { LivenessChallenge.randomChallenges() }
        val unique = results.toSet()
        assertTrue("Expected varied challenge sequences, got all identical", unique.size > 1)
    }

    @Test
    fun `randomChallenges never returns duplicates in one session`() {
        repeat(100) {
            val challenges = LivenessChallenge.randomChallenges()
            assertEquals("Challenges in one session must be unique", 2, challenges.toSet().size)
        }
    }

    @Test
    fun `randomChallenges uses unique values per session`() {
        repeat(100) {
            val c = LivenessChallenge.randomChallenges()
            assertEquals("Must return 2 challenges", 2, c.size)
            assertEquals("Challenges must be unique", 2, c.toSet().size)
        }
    }

    @Test
    fun `execute with empty challengeTypes list returns Success immediately`() = runTest {
        val challenge = LivenessChallenge()
        // Empty challenge list — the for loop never executes;
        // the guard returns Success(BLINK) as a sentinel value immediately.
        val result = challenge.execute(
            frameProvider = { null },
            challengeTypes = emptyList()
        )
        assertTrue("Expected Success for empty challenge list, got $result", result is ChallengeResult.Success)
    }
}
