package com.rakibjoy.problembuddy.data

import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.domain.repository.CodeforcesRepository
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PracticeUpdates @Inject constructor(
    private val api: CodeforcesRepository,
    private val library: LibraryRepository,
    private val settings: SettingsStore,
) {
    private val resume = MutableStateFlow(0L)
    val changes = combine(library.changes(), library.entries(), settings.goal.distinctUntilChanged(),
        settings.difficultyOffset.distinctUntilChanged(), resume) { _, _, _, _, _ -> Unit }

    suspend fun refresh() {
        api.invalidateHistory()
        resume.update { it + 1 }
    }
}
