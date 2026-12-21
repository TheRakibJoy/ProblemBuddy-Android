package com.rakibjoy.problembuddy.domain.usecase

import com.rakibjoy.problembuddy.domain.model.*
import java.time.*
import kotlin.math.abs
import kotlin.math.pow

/** Each accepted problem contributes once. Earlier wrong attempts still inform difficulty. */
class PracticeCoach(
    val rating: Int,
    private val history: List<Submission>,
    private val now: Long,
) {
    val attempts = history.asSequence().filter {
        it.problem.contestId > 0 && it.problem.problemIndex.isNotBlank() &&
            it.verdict != null && it.verdict !in setOf("TESTING", "SKIPPED")
    }.groupBy { it.problem.key }
    val accepted = attempts.mapNotNull { (key, group) ->
        group.filter { it.verdict == "OK" }.minOfOrNull { it.creationTimeSeconds }?.let { key to it }
    }.toMap()

    fun topics(library: List<Problem>): List<Topic> {
        val pool = library.distinctBy { it.key }.flatMap { p -> p.tags.distinct().map { it to p.key } }
            .groupBy({ it.first }, { it.second })
        val byTag = attempts.values.flatMap { group ->
            group.first().problem.tags.distinct().map { it to group }
        }.groupBy({ it.first }, { it.second })
        return (pool.keys + byTag.keys).map { tag ->
            val keys = pool[tag].orEmpty()
            val covered = keys.count { it in accepted }
            val groups = byTag[tag].orEmpty()
            var weight = 0.0
            var difficulty = 0.0
            var latest = 0L
            var unfinished = 0
            for (group in groups) {
                val p = group.first().problem
                val last = group.maxOf { it.creationTimeSeconds }
                latest = maxOf(last, latest)
                val age = (now - last).coerceAtLeast(0) / 86400.0
                val relevance = 0.5.pow(age / 90) / (1 + abs((p.rating ?: rating) - rating) / 300.0)
                val ac = accepted[p.key]
                if (ac == null) unfinished++
                val wrong = group.count { it.verdict != "OK" && (ac == null || it.creationTimeSeconds <= ac) }
                val struggle = if (ac == null) 1.0 else wrong.toDouble() / (wrong + 2)
                weight += relevance
                difficulty += relevance * struggle
            }
            val gap = 1 - (covered + 1.0) / (keys.size + 2.0)
            val rust = ((now - latest) / (86400.0 * 60)).coerceIn(0.0, 1.0)
            val score = .55 * ((difficulty + .5) / (weight + 1)) + .30 * gap + .15 * rust
            Topic(tag, covered, keys.size, groups.size, unfinished, score)
        }.sortedWith(compareByDescending<Topic> { it.score }.thenByDescending { it.available }.thenBy { it.tag })
    }

    fun upsolve(library: List<Problem>, excluded: Set<String>, contests: List<Int>): List<Problem> {
        val known = library.associateBy { it.key }
        val retries = attempts.values.map { it.maxBy { s -> s.creationTimeSeconds } }
            .filter { it.problem.key !in excluded }
            .sortedByDescending { it.creationTimeSeconds }.map { known[it.problem.key] ?: it.problem }
        val missed = library.filter { it.contestId in contests && it.key !in excluded &&
            (it.rating ?: 0) in (rating - 300)..(rating + 300) }
        return (retries + missed).distinctBy { it.key }.sortedWith(
            compareBy<Problem> { contests.indexOf(it.contestId).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
                .thenBy { if (it.key in attempts) 0 else 1 }
                .thenBy { abs((it.rating ?: rating) - rating) }
        ).take(80)
    }

    fun activity(): Triple<Int, Int, Boolean> {
        val zone = ZoneId.systemDefault()
        fun date(seconds: Long) = Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
        val today = date(now)
        val days = history.filter { it.verdict == "OK" }.map { date(it.creationTimeSeconds) }.toSet()
        val weekly = accepted.values.count { date(it) >= today.minusDays(6) }
        var cursor = if (today in days) today else today.minusDays(1)
        var streak = 0
        while (cursor in days) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return Triple(weekly, streak, today in days)
    }
}

fun dailyPlan(
    ranked: List<Problem>, retries: List<Problem>, target: Int,
    previous: List<Pair<String, String>>, known: Map<String, Problem>, solved: Set<String>,
    pending: Set<String> = emptySet(),
): List<Pick> {
    val picks = mutableListOf<Pick>()
    val roles = listOf("Warm-up", "Focus 1", "Focus 2", "Challenge", "Retry")
    val retained = previous.mapNotNull { (role, key) ->
        // Reserve the slot while Codeforces judges a submission so an acceptance
        // completes the original pick even after a restart.
        known[key]?.let { role to Pick(role, it, key in solved, key in pending && key !in solved) }
    }.toMap()
    val used = retained.values.map { it.problem.key }.toMutableSet()
    val retry = retries.firstOrNull { it.key !in used && abs((it.rating ?: target) - target) <= 400 }
        ?: retries.firstOrNull { it.key !in used }
    if ("Retry" !in retained && retry != null) used += retry.key
    for (role in roles) {
        retained[role]?.let { picks.add(it) } ?: run {
            val rest = ranked.filter { it.key !in used }
            val candidate = when (role) {
                "Warm-up" -> rest.firstOrNull { (it.rating ?: target) <= target }
                "Challenge" -> rest.firstOrNull { (it.rating ?: target) >= target + 100 }
                    ?: rest.firstOrNull { (it.rating ?: target) > target }
                "Retry" -> retry
                else -> rest.firstOrNull { (it.rating ?: target) in target..target + 100 } ?: rest.firstOrNull()
            }
            if (candidate != null) {
                picks += Pick(role, candidate)
                used += candidate.key
            }
        }
    }
    return picks
}
