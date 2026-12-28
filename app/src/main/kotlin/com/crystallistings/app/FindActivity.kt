package com.crystallistings.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** The activity this is shown in; null outside one. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
