package com.rakibjoy.problembuddy.domain.model

data class IngestProgress(
    val handle: String,
    val tier: Tier?,
    val done: Int,
    val total: Int,
    val phase: Phase,
    val error: String? = null,
) {
    enum class Phase { FETCHING_SUBMISSIONS, WRITING_CORPUS, COMPLETED, FAILED }
}
