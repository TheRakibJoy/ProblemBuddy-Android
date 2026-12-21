package com.rakibjoy.problembuddy.feature.recommend

import com.rakibjoy.problembuddy.domain.model.Filters
import com.rakibjoy.problembuddy.domain.model.Problem

data class RecommendState(
    val loading: Boolean = true,
    val problems: List<Problem> = emptyList(),
    val filters: Filters = Filters(),
    val error: String? = null,
    val filterSheetOpen: Boolean = false,
    val hasCorpus: Boolean = true,
    val stale: Boolean = false,
    val fetchedAtMillis: Long? = null,
    val hideTags: Boolean = false,
    val tags: List<String> = emptyList(),
    val reasons: Map<String, String> = emptyMap(),
    val upsolve: List<Problem> = emptyList(),
    val entries: Map<String, com.rakibjoy.problembuddy.domain.model.PracticeEntry> = emptyMap(),
    val totalMatching: Int? = null,
    val solvedKeys: Set<String> = emptySet(),
)
