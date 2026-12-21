package com.crystallistings.app.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.crystallistings.app.CrystalApplication
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.Sending
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

private const val TAG = "SendToShare"
private const val SENDING = "send-to-share"
private const val LISTING = "listing:"
private const val ID = "id"
private const val DONE = "done"
private const val TOTAL = "total"

/** Retried every few minutes, so a listing waiting for the server goes soon after it can be reached. */
private const val RETRY_MINUTES = 2L

/** Sends listings to the share in the background, with WorkManager, so it carries on after the app is closed. */
class SendToShare(private val work: WorkManager, private val settings: () -> SettingsStore) {

    /**
     * Queues listing [id], [total] photos and videos, to be sent once the phone has a network (only Wi-Fi with
     * Upload only on home Wi-Fi on). Sending one already queued does nothing. Returns false, queuing nothing,
     * if the share isn't set up in Settings.
     */
    fun send(id: String, total: Int): Boolean {
        val current = settings()
        val samba = current.samba.tidied()
        if (samba.server.isEmpty() || samba.share.isEmpty()) return false
        val network = if (current.homeWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<SendToShareWorker>()
            .setInputData(workDataOf(ID to id, TOTAL to total))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MINUTES, TimeUnit.MINUTES)
            .addTag(SENDING)
            .addTag("$LISTING$id")
            .build()
        work.enqueueUniqueWork("send-$id", ExistingWorkPolicy.KEEP, request)
        return true
    }

    /** Listings queued or being sent, by id, and how far along each is. */
    val sending: Flow<Map<String, Sending>> = work.getWorkInfosByTagFlow(SENDING).map { infos ->
        infos.mapNotNull { info -> sendingOf(info)?.let { listingOf(info) to it } }.toMap()
    }

    private fun listingOf(info: WorkInfo) = info.tags.first { it.startsWith(LISTING) }.removePrefix(LISTING)

    private fun sendingOf(info: WorkInfo): Sending? = when (info.state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> Sending.Waiting
        WorkInfo.State.RUNNING -> Sending.Uploading(info.progress.getInt(DONE, 0), info.progress.getInt(TOTAL, 0))
        else -> null
    }
}

/** Sends one listing to the share; any failure is tried again later. */
class SendToShareWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as CrystalApplication
        val id = checkNotNull(inputData.getString(ID))
        setProgress(workDataOf(DONE to 0, TOTAL to inputData.getInt(TOTAL, 0)))
        return try {
            // Blocking file, database and network work.
            withContext(Dispatchers.IO) {
                app.shareUpload.send(id, app.remoteFiles(app.settings.samba)) { done, total ->
                    setProgressAsync(workDataOf(DONE to done, TOTAL to total))
                }
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't send listing $id; will try again", e)
            Result.retry()
        }
    }
}
