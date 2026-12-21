package com.rakibjoy.problembuddy.core.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.rakibjoy.problembuddy.domain.model.IngestProgress
import com.rakibjoy.problembuddy.domain.model.TrainingJob
import com.rakibjoy.problembuddy.domain.repository.TrainingJobRepository
import com.rakibjoy.problembuddy.domain.usecase.IngestHandleUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.collect

@HiltWorker
class IngestWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val useCase: IngestHandleUseCase,
    private val trainingJobRepo: TrainingJobRepository,
) : CoroutineWorker(context, params) {

    // On API 26–30 expedited work requests this before doWork starts.
    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo("Syncing mentor")

    override suspend fun doWork(): Result {
        val raw = inputData.getString(KEY_HANDLES).orEmpty()
        val handles = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (handles.isEmpty()) return Result.failure()

        val handle = handles.singleOrNull() ?: return Result.failure()
        var jobId = 0L
        suspend fun record(status: TrainingJob.Status, done: Int = 0, total: Int = 0, error: String? = null) {
            val id = trainingJobRepo.upsert(
                TrainingJob(jobId, handle, status, null, done, total, error, System.currentTimeMillis())
            )
            // Room returns -1 for updates. Keep the original inserted id.
            if (jobId == 0L) jobId = id
        }
        return try {
            setForeground(createForegroundInfo("Syncing $handle"))
            var success = false
            useCase(handles).collect { progress ->
                when (progress.phase) {
                    IngestProgress.Phase.FETCHING_SUBMISSIONS -> record(TrainingJob.Status.RUNNING)
                    IngestProgress.Phase.WRITING_CORPUS ->
                        record(TrainingJob.Status.RUNNING, total = progress.total)
                    IngestProgress.Phase.FAILED -> record(TrainingJob.Status.FAILED, error = progress.error)
                    IngestProgress.Phase.COMPLETED -> {
                        record(TrainingJob.Status.SUCCESS, progress.done, progress.total)
                        success = true
                    }
                }
            }
            if (success) Result.success() else Result.failure()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            record(TrainingJob.Status.FAILED, error = e.message ?: "Could not sync mentor")
            Result.failure()
        }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        ensureChannel()
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("ProblemBuddy mentors")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = NotificationManagerCompat.from(applicationContext)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Ingest",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Mentor sync progress"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val KEY_HANDLES = "handles"
        private const val CHANNEL_ID = "ingest"
        private const val NOTIFICATION_ID = 4242
    }
}
