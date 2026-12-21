package com.rakibjoy.problembuddy.domain.usecase

import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.math.abs
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GetRecommendationsUseCase @Inject constructor(
    private val codeforces: CodeforcesRepository,
    private val library: LibraryRepository,
    private val settingsStore: SettingsStore,
) {
    private val lock = Mutex()

    suspend operator fun invoke(filters: Filters): Result<RecommendationsResult> =
        withContext(Dispatchers.Default) {
            lock.withLock {
                try {
                    Result.success(load(filters))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) { Result.failure(e) }
            }
        }

    private suspend fun load(filters: Filters): RecommendationsResult {
        val handle = settingsStore.cfHandle.first()?.takeIf { it.isNotBlank() } ?: error("No handle set")
        val profile = codeforces.userInfoWithFallback(handle).getOrThrow()
        val status = codeforces.userStatusWithFallback(handle, 1, 100_000).getOrThrow()
        val goal = settingsStore.goal.first()
        val rating = profile.value.rating ?: profile.value.maxRating ?: 800
        val base = (rating + settingsStore.difficultyOffset.first()).coerceIn(800, 3500)
        val goalBoost = if ((goal?.floor ?: 0) > rating) 100 else 0
        val lower = filters.minRating ?: if (filters.maxRating == null) base - 100 else 0
        val upper = filters.maxRating ?: if (filters.minRating == null) base + 200 else Int.MAX_VALUE
        val problems = library.problems()
        val user = PracticeCoach(rating, status.value, System.currentTimeMillis() / 1000)
        val entries = library.entries().first()
        val solved = user.accepted.keys + entries.filter { it.solved }.map { it.problem.key }
        val skipped = entries.filter { it.skipped }.map { it.problem.key }.toSet()
        val pending = status.value.filter { it.verdict == null || it.verdict == "TESTING" }
            .map { it.problem.key }.toSet()
        val broken = (problems.asSequence() + status.value.asSequence().map { it.problem })
            .filter { "*broken" in it.tags }.map { it.key }.toSet()
        val excluded = solved + skipped + pending + broken
        val available = problems.filter { it.key !in excluded }
        val topics = user.topics(problems.filter { (it.rating ?: 0) in (base - 200)..(base + 300) })
        val weak = topics.filter { it.available > 0 && !it.tag.startsWith("*") }.take(10).associateBy { it.tag }
        val scores = topics.associate { it.tag to it.score }
        val day = LocalDate.now()
        val seed = "$handle/$day"
        fun rank(pool: List<Problem>) = pool.map { p ->
            val proximity = 1.0 / (1 + abs((p.rating ?: base) - base - goalBoost) / 150.0)
            val topic = p.tags.mapNotNull { scores[it] }.average().takeUnless { it.isNaN() } ?: .5
            val variance = (("$seed/${p.key}".hashCode() * 2654435761L) and 65535) / 65535.0
            p to (topic * .53 + proximity * .23 + p.mentors.size.coerceAtMost(3) * .04 + variance * .12)
        }.sortedByDescending { it.second }.map { it.first }
        val matches = rank(available.filter { p ->
            (p.rating ?: 0) in lower..upper &&
                (filters.includeTags.isEmpty() || p.tags.any { it in filters.includeTags }) &&
                p.tags.none { it in filters.excludeTags } &&
                (!filters.weakOnly || weak.isEmpty() || p.tags.any { it in weak })
        })
        val contests = status.value.asSequence().filter { it.participantType == "CONTESTANT" }
            .map { it.problem.contestId }.distinct().take(5).toList()
        val upsolve = user.upsolve(problems, excluded, contests)
        val dailyPool = available.filter { (it.rating ?: 0) in (base - 100)..(base + 200) }
        val focus = dailyPool.filter { p -> p.tags.any { it in weak } }
        val daily = rank(focus) + rank(dailyPool.filter { p -> p.tags.none { it in weak } })
        val stamp = "$seed/$base/${goal?.name}"
        val previous = if (settingsStore.dailyProblemDate.first() == stamp) {
            settingsStore.dailyProblemJson.first().orEmpty().split('|').mapNotNull {
                if ('=' in it) it.substringBefore('=') to it.substringAfter('=') else null
            }
        } else emptyList()
        val known = (status.value.asReversed().map { it.problem } + problems)
            .filter { it.key !in skipped && it.key !in broken }.associateBy { it.key }
        val plan = dailyPlan(daily, upsolve.filter { it.key in user.attempts }, base, previous, known, solved, pending)
        if (settingsStore.cfHandle.first() == handle) {
            settingsStore.setDailyProblem(stamp, plan.joinToString("|") { "${it.role}=${it.problem.key}" })
        }
        val shown = matches.take(filters.count.coerceIn(1, 50))
        val reasons = (shown + plan.map { it.problem } + upsolve).associate { p ->
            val delta = (p.rating ?: rating) - rating
            val tag = p.tags.mapNotNull { weak[it] }.maxByOrNull { it.score }
            val reason = when {
                p.key in user.attempts && p.key !in solved -> {
                    val count = user.attempts.getValue(p.key).size
                    if (count == 1) "Retry after one attempt" else "Retry after $count attempts"
                }
                p.contestId in contests -> "From a recent contest"
                tag != null && tag.unfinished > 0 -> "${tag.tag} · ${tag.unfinished} unfinished"
                tag != null -> "${tag.tag} · ${tag.covered} of ${tag.available} covered"
                delta > 0 -> "+$delta above your rating"
                delta == 0 -> "At your rating"
                else -> "${-delta} below your rating"
            }
            p.key to reason
        }
        val (week, streak, today) = user.activity()
        return RecommendationsResult(shown, profile.stale || status.stale, minOf(profile.fetchedAt, status.fetchedAt),
            matches.size, problems.size, rating, topics, upsolve, plan, solved,
            problems.flatMap { it.tags }.distinct().sorted(), goal, contests, excluded, reasons, week, streak,
            today, profile.value, acceptedCount = user.accepted.size)
    }
}
