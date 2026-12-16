package app.yarn.work

import android.content.Context
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.yarn.YarnApplication
import app.yarn.data.db.MessageStatus
import app.yarn.notifications.Notifier
import java.util.concurrent.TimeUnit
import app.yarn.R

private val Context.container get() = (applicationContext as YarnApplication).container

private fun foregroundInfo(context: Context, text: String): ForegroundInfo {
    val n = context.container.notifier.backgroundNotification(text)
    // Only shown on Android 10/11, where expedited work runs as a short foreground service.
    return ForegroundInfo(Notifier.BACKGROUND_ID, n)
}

/**
 * Analyses and saves one message. If analysing it fails, it's filed plainly (and the error kept for
 * the feedback report) so a single odd message can never hold up sorting the rest of the inbox.
 */
private suspend fun annotateSafely(c: app.yarn.AppContainer, m: app.yarn.data.db.MessageEntity) {
    val result = try {
        c.engine.annotate(m)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (t: Throwable) {
        app.yarn.CrashLog.record(t, fatal = false)
        c.engine.fallback(m) to emptyList()
    }
    c.db.messages().update(result.first)
    c.db.messages().replaceEntities(m.id, "rules", result.second)
}

/** Drains the outgoing queue. Needs no network constraint: SMS uses the cellular radio. */
class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        c.sender.processQueue()
        c.sender.reschedule()
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(applicationContext, applicationContext.getString(R.string.bg_sending))

    companion object {
        fun enqueue(context: Context, delayMillis: Long = 0) {
            val wm = WorkManager.getInstance(context)
            if (delayMillis <= 0) {
                wm.enqueueUniqueWork(
                    "send-now", ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<SendWorker>()
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build(),
                )
            } else {
                wm.enqueueUniqueWork(
                    "send-later", ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<SendWorker>().setInitialDelay(delayMillis, TimeUnit.MILLISECONDS).build(),
                )
            }
        }
    }
}

/** Retries a failed MMS download after a backoff; MMS needs mobile data, so require a network. */
class MmsDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1)
        val c = applicationContext.container
        val m = c.db.messages().get(id) ?: return Result.success()
        if (m.status == MessageStatus.DOWNLOAD_FAILED || m.status == MessageStatus.PENDING_DOWNLOAD) c.incoming.download(id)
        return Result.success()
    }

    companion object {
        private const val KEY_ID = "id"
        fun enqueue(context: Context, messageId: Long, delayMillis: Long) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "mms-download-$messageId", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<MmsDownloadWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                    .setInputData(workDataOf(KEY_ID to messageId))
                    .build(),
            )
        }
    }
}

/**
 * Imports the system message store, then analyses everything not yet analysed (newest first),
 * in small batches so the inbox stays responsive during a large first import.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        c.sync.sync()
        c.engine.ensureFilters()
        var processed = 0
        val toSort = c.db.messages().unanalyzedCount()
        try {
            while (!isStopped) {
                val batch = c.db.messages().unanalyzed(200)
                if (batch.isEmpty()) break
                c.progress.update(JobKind.SORTING, processed, toSort)
                val touched = HashSet<Long>()
                for (m in batch) {
                    annotateSafely(c, m)
                    touched += m.conversationId
                }
                touched.forEach { c.db.conversations().refresh(it) }
                processed += batch.size
                c.progress.update(JobKind.SORTING, processed, maxOf(toSort, processed))
            }
        } finally {
            c.progress.finish(JobKind.SORTING)
        }
        runCatching { c.smartSorter.sortRecent(limit = 60) }
        val firstImport = !c.settings.current().initialImportDone
        // The first import sorted everything with this version's rules: no re-sort needed until the next update.
        c.settings.update { it.copy(initialImportDone = true, sortedForApp = if (firstImport) app.yarn.BuildConfig.VERSION_CODE else it.sortedForApp) }
        // Auto-clean chosen during setup runs right after the first import, not hours later.
        if (firstImport && app.yarn.telephony.DefaultSmsApp.isDefault(applicationContext)) runCatching { c.cleaner.autoClean() }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(applicationContext, applicationContext.getString(R.string.bg_organising))

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "sync", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<SyncWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build(),
            )
        }
    }
}

/**
 * Re-runs analysis. After the user changes spam sensitivity or resets learning, for every message, with
 * progress shown. After an app update or new spam rules from the website, quietly: only the last
 * [RECENT_DAYS] days, nothing shown, so thousands of older messages never shuffle between tabs. Works in
 * batches, each saved in one transaction; a quiet run resumes where it stopped if Android ends it early.
 */
class ReanalyzeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val quiet = inputData.getBoolean(KEY_UPDATE, false)
        val version = app.yarn.BuildConfig.VERSION_CODE
        c.engine.reload()
        c.engine.ensureFilters()
        val since = if (quiet) System.currentTimeMillis() - RECENT_DAYS * 86_400_000L else 0L
        val fresh = inputData.getBoolean(KEY_FRESH, false) && runAttemptCount == 0
        val start = c.settings.current().let { if (quiet && !fresh && it.resortCursorFor == version) it.resortCursor else 0L }
        val total = if (quiet) 0 else c.db.messages().count()
        var done = 0
        var cursor = start
        if (!quiet) c.progress.update(JobKind.RESORTING, done, total)
        try {
            while (!isStopped) {
                val page = if (quiet) c.db.messages().pageAfterSince(cursor, since, BATCH) else c.db.messages().pageAfter(cursor, BATCH)
                if (page.isEmpty()) break
                val touched = HashSet<Long>()
                c.db.withTransaction {
                    for (m in page) {
                        if (m.outgoing) continue
                        annotateSafely(c, m)
                        touched += m.conversationId
                    }
                    touched.forEach { c.db.conversations().refresh(it) }
                }
                cursor = page.last().id
                done += page.size
                if (quiet) c.settings.update { it.copy(resortCursor = cursor, resortCursorFor = version) }
                else c.progress.update(JobKind.RESORTING, done, maxOf(total, done))
            }
            if (isStopped) return Result.retry()
            c.settings.update { it.copy(sortedForApp = version, resortCursor = 0, resortCursorFor = 0) }
            if (!quiet) c.progress.complete(JobKind.RESORTING, maxOf(total, done))
            // Let the on-device model take a second look at whatever the rules were unsure about.
            runCatching { c.smartSorter.sortRecent(limit = 150) }
        } finally {
            if (!quiet) c.progress.finish(JobKind.RESORTING)
        }
        return Result.success()
    }

    companion object {
        private const val KEY_UPDATE = "after_update"
        private const val KEY_FRESH = "fresh"
        private const val BATCH = 400
        /** How far back a quiet recheck goes. */
        const val RECENT_DAYS = 30

        /** After a settings change: every message, starting over, replacing any re-sort under way. */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("reanalyze", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReanalyzeWorker>().build())
        }

        /** After an app update: the recent messages, quietly, once (resuming an interrupted run). */
        fun enqueueAfterUpdate(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "reanalyze", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ReanalyzeWorker>().setInputData(workDataOf(KEY_UPDATE to true)).build(),
            )
        }

        /**
         * After new spam rules or a new spam list from the website: the recent messages, quietly, from the
         * start. It waits for a run already under way (a full re-sort is never cut short by it).
         */
        fun enqueueRecheck(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "reanalyze", ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<ReanalyzeWorker>().setInputData(workDataOf(KEY_UPDATE to true, KEY_FRESH to true)).build(),
            )
        }
    }
}

/** Daily housekeeping: OTP/spam retention, stuck states, provider reconciliation, temp files. */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val s = c.settings.current()
        val now = System.currentTimeMillis()
        // Auto-clean needs the SMS role, or deleted messages would linger in the system store.
        // Automatic clean-up is part of Yarn Pro.
        if (c.licence.isPro && s.initialImportDone && app.yarn.telephony.DefaultSmsApp.isDefault(applicationContext)) c.cleaner.autoClean(s, now)
        c.bin.emptyExpired(now)
        c.sender.processQueue()
        c.sync.sync()
        c.sync.reconcileDeletions()
        c.db.conversations().deleteEmpty()
        // Businesses without a logo, by sender ID only, when the user agreed to share them.
        if (s.shareLogos == true && s.initialImportDone) {
            val samples = s.shareLogosNotice >= app.yarn.ui.common.LogoRequests.SHARE_NOTICE
            app.yarn.ui.common.LogoRequests.shareMissing(applicationContext, withSamples = samples)
        }
        app.yarn.messaging.MediaTools.mmsDir(applicationContext).listFiles()?.forEach { f ->
            if (now - f.lastModified() > 86_400_000L) f.delete()
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "maintenance", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<MaintenanceWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build(),
            )
        }
    }
}

/** Deletes expired one-time codes shortly after they stop being useful. */
class OtpCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        if (!app.yarn.telephony.DefaultSmsApp.isDefault(applicationContext)) return Result.success()
        val s = c.settings.current()
        if (s.otpAutoDeleteMinutes <= 0 || !c.licence.isPro) return Result.success()
        val ids = c.db.messages().junkIds(listOf("OTP"), System.currentTimeMillis() - s.otpAutoDeleteMinutes * 60_000L)
        if (ids.isNotEmpty()) {
            val chats = c.db.messages().getAll(ids).map { it.conversationId }.distinct()
            c.cleaner.clean(ids)
            // Drop (or refresh) the code's notification once the code itself is gone.
            chats.forEach { c.notifier.notifyConversation(it, alert = false) }
        }
        return Result.success()
    }

    companion object {
        /** Runs once [minutes] (+1) after the latest code; a newer code pushes it back. */
        fun schedule(context: Context, minutes: Int) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "otp-cleanup", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<OtpCleanupWorker>().setInitialDelay(minutes + 1L, TimeUnit.MINUTES).build(),
            )
        }
    }
}

/** Daily encrypted backup to the user's Google Drive, on Wi-Fi while charging. */
class GoogleBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val s = c.settings.current()
        if (s.googleAccount == null || !s.autoBackup) return Result.success()
        // Only works silently when access was granted before; otherwise wait for the user.
        val token = runCatching { c.drive.token(s.googleAccount) }.getOrElse { return Result.success() }
        c.licence.anchorTrialInDrive(c.drive, token)
        // Automatic daily backup is part of Yarn Pro; backing up by hand stays free.
        if (!c.licence.isPro) return Result.success()
        val result = c.backup.backupToGoogle(c.drive, token, s.backupMedia) ?: return if (runAttemptCount < 3) Result.retry() else Result.success()
        c.settings.update { it.copy(lastBackupAt = System.currentTimeMillis(), lastBackupBytes = result.first) }
        c.backup.reset()
        return Result.success()
    }

    companion object {
        private const val NAME = "google-backup"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork(NAME); return }
            wm.enqueueUniquePeriodicWork(
                NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<GoogleBackupWorker>(24, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(androidx.work.NetworkType.UNMETERED)
                            .setRequiresCharging(true)
                            .build(),
                    )
                    .build(),
            )
        }
    }
}
