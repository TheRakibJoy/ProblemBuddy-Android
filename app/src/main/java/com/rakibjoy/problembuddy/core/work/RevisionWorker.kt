package com.rakibjoy.problembuddy.core.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import dagger.assisted.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class RevisionScheduler @Inject constructor(@ApplicationContext context: Context) {
    private val work = WorkManager.getInstance(context)

    fun update(entry: PracticeEntry) {
        val name = "revision-${entry.problem.key}"
        val at = entry.reviewAt
        if (at == null) {
            work.cancelUniqueWork(name)
            return
        }
        val request = OneTimeWorkRequestBuilder<RevisionWorker>()
            .addTag("revision")
            .setInputData(workDataOf("problem" to entry.problem.key, "due" to at))
            .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }
}

@HiltWorker
class RevisionWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val library: LibraryRepository, private val notifier: DailyProblemNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val key = inputData.getString("problem") ?: return Result.failure()
        val due = inputData.getLong("due", 0)
        val entry = library.entries().first().find { it.problem.key == key && it.reviewAt == due }
        if (entry != null) notifier.showDailyProblem(entry.problem, revision = true)
        return Result.success()
    }
}
