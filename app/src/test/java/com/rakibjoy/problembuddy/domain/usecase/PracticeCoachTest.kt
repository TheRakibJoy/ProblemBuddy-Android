package com.rakibjoy.problembuddy.domain.usecase

import com.rakibjoy.problembuddy.domain.model.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PracticeCoachTest {
    private val now = 1_800_000_000L
    private fun problem(id: Int, rating: Int = 1300, tag: String = "dp") =
        Problem(id, "A", "Sample $id", rating, listOf(tag))
    private fun attempt(p: Problem, verdict: String, id: Long = 1) = Submission(id, p, verdict, now - 100 + id)

    @Test fun acceptsCountOnceAndWrongAttemptsRaisePriority() {
        val a = problem(1)
        val b = problem(2, tag = "math")
        val coach = PracticeCoach(1300, listOf(attempt(a, "WRONG_ANSWER"), attempt(a, "OK", 2),
            attempt(a, "OK", 3), attempt(b, "OK", 4)), now)
        val topics = coach.topics(listOf(a, a, b))
        assertEquals("dp", topics.first().tag)
        assertEquals(1, topics.first().covered)
        assertEquals(1, topics.first().available)
        assertTrue(topics.first().score > topics.last().score)
    }

    @Test fun upsolveExcludesAcceptedSkippedAndPendingAttempts() {
        val user = PracticeCoach(1300, listOf(attempt(problem(1), "OK"), attempt(problem(2), "TESTING"),
            attempt(problem(3), "WRONG_ANSWER"), attempt(problem(4), "TIME_LIMIT_EXCEEDED")), now)
        assertEquals(listOf(problem(5), problem(4)), user.upsolve(listOf(problem(5)), user.accepted.keys + "3-A", listOf(5)))
    }

    @Test fun planKeepsCompletedPicksAndReservesRetry() {
        val pool = listOf(problem(1, 1200), problem(2), problem(3), problem(4, 1500), problem(5))
        val retry = listOf(pool.last())
        val all = pool.associateBy { it.key }
        val plan = dailyPlan(pool, retry, 1300, emptyList(), all, emptySet())
        assertEquals(5, plan.map { it.problem.key }.distinct().size)
        assertEquals("Retry", plan.last().role)
        val again = dailyPlan(pool.reversed(), retry, 1300, plan.map { it.role to it.problem.key }, all, setOf("1-A"))
        assertTrue(again.first().complete)
        assertEquals(plan.drop(1), again.drop(1))
    }
}
