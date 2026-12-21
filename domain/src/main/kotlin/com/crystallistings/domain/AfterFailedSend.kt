package com.crystallistings.domain

/** What to do after a send to the share fails. */
sealed interface AfterFailure {
    /** Try again later. */
    data object Retry : AfterFailure

    /** Stop: trying again won't help until she fixes something. [reason] says what went wrong, if known. */
    data class Stop(val reason: String?) : AfterFailure
}

/** How many tries a send gets before it stops, for failures that waiting might not fix. */
private const val SEND_TRIES = 3

/**
 * Whether a send that failed with [error] is tried again. [tries] counts the failed tries so far, this one
 * included, leaving out the times the server couldn't be reached: those are waited for, however many. A
 * refused login stops at once; anything else stops on the third try.
 */
fun afterFailedSend(error: Throwable, tries: Int): AfterFailure = when {
    error is ShareUnreachable -> AfterFailure.Retry
    error is ShareRefused -> AfterFailure.Stop(error.reason)
    tries < SEND_TRIES -> AfterFailure.Retry
    else -> AfterFailure.Stop(error.message)
}
