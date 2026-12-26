package com.example.workers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RSillkApp
import com.example.core.database.EntityMappers.toDomain
import com.example.core.database.EntityMappers.toEntity
import com.example.domain.model.PushMode
import java.util.concurrent.TimeUnit

/**
 * Resumes queued offline GitHub push/sync operations once connectivity returns.
 * Uses Unique Work + exponential backoff to avoid duplicate writes to the same branch.
 */
class GitHubSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RSillkApp ?: return Result.failure()
        val repo = app.container.repository
        val dao = app.container.database.dao()

        val pending = dao.getPendingSyncOperations()
        if (pending.isEmpty()) return Result.success()

        var anyRetryableFailure = false
        for (opEntity in pending) {
            val op = opEntity.toDomain()
            val targetRepo = dao.getRepositoryById(op.repoId)?.toDomain() ?: continue
            if (targetRepo.owner.isBlank()) continue

            dao.updateSyncOperation(op.copy(status = "RUNNING", updatedAt = System.currentTimeMillis()).toEntity())
            runCatching {
                when (op.operationType) {
                    "PUSH" -> {
                        val skillId = op.skillId ?: return@runCatching
                        val pushMode = runCatching { PushMode.valueOf(op.pushMode) }.getOrDefault(PushMode.UNPACKED_FOLDER)
                        val res = repo.pushSkillsToRepo(targetRepo, listOf(skillId), pushMode)
                        dao.updateSyncOperation(
                            op.copy(
                                status = "SUCCEEDED",
                                commitSha = res.commitSha,
                                errorMessage = null,
                                updatedAt = System.currentTimeMillis()
                            ).toEntity()
                        )
                    }
                    else -> {
                        dao.updateSyncOperation(op.copy(status = "SUCCEEDED", updatedAt = System.currentTimeMillis()).toEntity())
                    }
                }
            }.onFailure { err ->
                anyRetryableFailure = true
                dao.updateSyncOperation(
                    op.copy(
                        status = "FAILED",
                        retryCount = op.retryCount + 1,
                        errorMessage = err.message,
                        updatedAt = System.currentTimeMillis()
                    ).toEntity()
                )
            }
        }
        return if (anyRetryableFailure && runAttemptCount < 4) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "rsillk_github_sync_queue"

        fun enqueueImmediate(context: Context, wifiOnly: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<GitHubSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.KEEP, req)
        }
    }
}

/**
 * Periodically checks R-sillk-apk releases (never touches skill library repositories).
 */
class AppUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RSillkApp ?: return Result.failure()
        return runCatching {
            app.container.repository.checkAppUpdate()
            Result.success()
        }.getOrDefault(Result.success())
    }

    companion object {
        private const val UNIQUE_PERIODIC = "rsillk_app_update_check"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<AppUpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
