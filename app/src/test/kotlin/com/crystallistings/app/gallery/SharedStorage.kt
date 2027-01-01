package com.crystallistings.app.gallery

import android.os.Environment
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

/**
 * The simulated phone's shared storage, with Pictures, DCIM and the rest inside it as on a real phone: Robolectric
 * otherwise keeps those somewhere else.
 */
fun sharedStorage(): File {
    val storage = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).parentFile!!
    ShadowEnvironment.setExternalStorageDirectory(storage.toPath())
    return storage
}

/** Every file in this folder and those inside it, hidden ones too, by path. */
fun File.allFiles(): List<String> = walk().filter { it.isFile }.map { it.relativeTo(this).path }.sorted().toList()
