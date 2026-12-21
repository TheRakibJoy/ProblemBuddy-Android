package com.rakibjoy.problembuddy.domain.model

val Problem.key get() = "$contestId-$problemIndex"
val Problem.title get() = name.ifBlank { "Problem $contestId$problemIndex" }
val Problem.url get() = "https://codeforces.com/problemset/problem/$contestId/$problemIndex"

data class PracticeEntry(
    val problem: Problem,
    val bookmarked: Boolean = false,
    val collection: String = "",
    val note: String = "",
    val reviewAt: Long? = null,
    val skipped: Boolean = false,
    val solved: Boolean = false,
) {
    val saved get() = bookmarked || collection.isNotBlank() || note.isNotBlank() || reviewAt != null
}

data class Pick(
    val role: String,
    val problem: Problem,
    val complete: Boolean = false,
    val pending: Boolean = false,
)

data class Topic(
    val tag: String,
    val covered: Int,
    val available: Int,
    val attempts: Int,
    val unfinished: Int,
    val score: Double,
) {
    val coverage get() = covered.toFloat() / available.coerceAtLeast(1)
}
