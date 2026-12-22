package com.crystallistings.app.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.crystallistings.app.CrystalApplication
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.AfterFailure
import com.crystallistings.domain.ShareUnreachable
import com.crystallistings.domain.afterFailedSend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "SendPurchase"
private const val ID = "id"
private const val REASON = "reason"
private const val TRIES = "purchase-tries"
private const val RETRY_MINUTES = 2L

/**
 * Sends bulk purchases to the share's Purchases folder in the background, with WorkManager, as listings are sent: once
 * the phone has a network (only Wi-Fi with Upload only on home Wi-Fi on), waiting for as long as the server can't be
 * reached.
 */
class SendPurchase(private val work: WorkManager, private val settings: () -> SettingsStore) {

    /**
     * Queues purchase [id]'s folder, as it is on the phone when it goes, to be sent to the share. Queued again, it
     * replaces the send still waiting. Returns false, queuing nothing, if the share isn't set up in Settings.
     */
    fun send(id: String): Boolean {
        val current = settings()
        // Only whether it is set up: the password is read when it goes.
        if (!current.shareSetUp) return false
        val network = if (current.homeWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<SendPurchaseWorker>()
            .setInputData(workDataOf(ID to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MINUTES, TimeUnit.MINUTES)
            .build()
        work.enqueueUniqueWork("purchase-$id", ExistingWorkPolicy.REPLACE, request)
        return true
    }
}

/** Sends one purchase's folder to the share; tried again later unless waiting won't fix what went wrong. */
class SendPurchaseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as CrystalApplication
        val purchase = checkNotNull(inputData.getString(ID))
        return try {
            // Blocking file and network work.
            withContext(Dispatchers.IO) { app.purchases.send(purchase, app.remoteFiles(app.settings.samba)) }
            forgetTries()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // As for listings: the waits for the server aren't counted as tries.
            val tries = triesSoFar() + if (e is ShareUnreachable) 0 else 1
            when (val next = afterFailedSend(e, tries)) {
                AfterFailure.Retry -> {
                    Log.w(TAG, "Couldn't send purchase $purchase; will try again", e)
                    keepTries(tries)
                    Result.retry()
                }
                is AfterFailure.Stop -> {
                    Log.w(TAG, "Couldn't send purchase $purchase; giving up", e)
                    forgetTries()
                    Result.failure(workDataOf(REASON to next.reason))
                }
            }
        }
    }

    /** Failed tries of this send, by its work id, so a purchase queued again begins with none. */
    private val triesKept get() = applicationContext.getSharedPreferences(TRIES, Context.MODE_PRIVATE)

    private fun triesSoFar() = triesKept.getInt(id.toString(), 0)

    private fun keepTries(count: Int) = triesKept.edit().putInt(id.toString(), count).apply()

    private fun forgetTries() = triesKept.edit().remove(id.toString()).apply()
}
