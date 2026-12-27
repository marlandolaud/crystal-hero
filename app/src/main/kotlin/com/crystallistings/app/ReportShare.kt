package com.crystallistings.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Android's share sheet, offering a year-end report's CSV and PDF [files], in that order, to email, Drive or any app:
 * the files themselves, unchanged, through the app's FileProvider, readable by the app she picks.
 */
fun reportShareChooser(context: Context, files: List<File>): Intent {
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
    // The read grant goes with the URIs in the ClipData, so every file is listed there too.
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(intent, null)
}
