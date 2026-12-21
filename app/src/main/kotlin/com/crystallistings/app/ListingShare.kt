package com.crystallistings.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.crystallistings.domain.shareMimeType
import java.io.File

/**
 * Sends a listing's photo and video [files], in the order given, to another app: the files themselves, unchanged,
 * through the app's FileProvider, readable by the app she picks.
 */
fun listingShareIntent(context: Context, files: List<File>): Intent {
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
    }
    // The read grant goes with the URIs in the ClipData, so every file is listed there too.
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    return intent
        .setType(shareMimeType(files.map { it.name }))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Android's share sheet, offering listing [files] (see [listingShareIntent]) to Depop, Marketplace or any app. */
fun listingShareChooser(context: Context, files: List<File>): Intent =
    Intent.createChooser(listingShareIntent(context, files), null)
