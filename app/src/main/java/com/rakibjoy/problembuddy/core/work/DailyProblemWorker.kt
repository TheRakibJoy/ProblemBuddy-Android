package com.rakibjoy.problembuddy.core.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.domain.model.Filters
import com.rakibjoy.problembuddy.domain.usecase.GetRecommendationsUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class DailyProblemWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val getRecommendations: GetRecommendationsUseCase,
    private val settings: SettingsStore,
    private val notifier: DailyProblemNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!settings.dailyNotificationEnabled.first()) return Result.success()
        val result = getRecommendations(Filters()).getOrNull()
            ?: return if (runAttemptCount < 3) Result.retry() else Result.failure()
        val next = result.plan.firstOrNull { !it.complete } ?: return Result.success()
        if (settings.dailyNotificationEnabled.first()) notifier.showDailyProblem(next.problem)
        return Result.success()
    }
}
