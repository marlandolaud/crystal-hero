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
import com.crystallistings.app.editor.writeThumbnail
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.AfterFailure
import com.crystallistings.domain.Sending
import com.crystallistings.domain.ShareUnreachable
import com.crystallistings.domain.afterFailedSend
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
private const val REASON = "reason"
private const val TRIES = "send-tries"

/** Retried every few minutes, so a listing waiting for the server goes soon after it can be reached. */
private const val RETRY_MINUTES = 2L

/** Sends listings to the share in the background, with WorkManager, so it carries on after the app is closed. */
class SendToShare(private val work: WorkManager, private val settings: () -> SettingsStore) {

    /**
     * Queues listing [id], [total] photos and videos, to be sent once the phone has a network (only Wi-Fi with
     * Upload only on home Wi-Fi on). Sending one already queued does nothing; one that couldn't be sent is sent
     * afresh. Returns false, queuing nothing, if the share isn't set up in Settings.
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

    /** Listings queued, being sent or that couldn't be sent, by id, and how far along each is. */
    val sending: Flow<Map<String, Sending>> = work.getWorkInfosByTagFlow(SENDING).map { infos ->
        infos.mapNotNull { info -> sendingOf(info)?.let { listingOf(info) to it } }.toMap()
    }

    private fun listingOf(info: WorkInfo) = info.tags.first { it.startsWith(LISTING) }.removePrefix(LISTING)

    private fun sendingOf(info: WorkInfo): Sending? = when (info.state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> Sending.Waiting
        WorkInfo.State.RUNNING -> Sending.Uploading(info.progress.getInt(DONE, 0), info.progress.getInt(TOTAL, 0))
        WorkInfo.State.FAILED -> Sending.Failed(info.outputData.getString(REASON))
        else -> null
    }
}

/**
 * Sends one listing to the share. A failure is tried again later, unless waiting won't fix it: then it stops,
 * with the reason in its output.
 */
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
            forgetTries()
            if (app.settings.removeAfterUpload) removeFromPhone(app, id)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // WorkManager's runAttemptCount counts the waits for the server too, so the tries are kept here.
            val tries = triesSoFar() + if (e is ShareUnreachable) 0 else 1
            when (val next = afterFailedSend(e, tries)) {
                AfterFailure.Retry -> {
                    Log.w(TAG, "Couldn't send listing $id; will try again", e)
                    keepTries(tries)
                    Result.retry()
                }
                is AfterFailure.Stop -> {
                    Log.w(TAG, "Couldn't send listing $id; giving up", e)
                    forgetTries()
                    Result.failure(workDataOf(REASON to next.reason))
                }
            }
        }
    }

    /**
     * Removes listing [id]'s full-size files, now every one is verified on the share, then its copies in the gallery.
     * What couldn't be removed stays, and she can still remove it from the listing, which says so: the send itself went
     * through.
     */
    private suspend fun removeFromPhone(app: CrystalApplication, id: String) {
        try {
            withContext(Dispatchers.IO) {
                app.listings.removeFromPhone(id, ::writeThumbnail)
                app.gallery.remove(id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Sent listing $id, but couldn't remove all of it from the phone and its gallery", e)
        }
    }

    /** Failed tries of this send, by its work id, so a send she starts again begins with none. */
    private val triesKept get() = applicationContext.getSharedPreferences(TRIES, Context.MODE_PRIVATE)

    private fun triesSoFar() = triesKept.getInt(id.toString(), 0)

    private fun keepTries(count: Int) = triesKept.edit().putInt(id.toString(), count).apply()

    private fun forgetTries() = triesKept.edit().remove(id.toString()).apply()
}
