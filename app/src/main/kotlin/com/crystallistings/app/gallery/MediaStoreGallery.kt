package com.crystallistings.app.gallery

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.crystallistings.domain.Gallery
import com.crystallistings.domain.galleryFileNames
import com.crystallistings.domain.isVideo
import com.crystallistings.domain.unusedFolder
import java.io.File
import java.io.IOException

/** Where on the phone listings' folders are. */
internal sealed interface Place {
    /** Where every copy went up to version 0.2.0. */
    data object Dcim : Place

    data object Pictures : Place

    /** In the folder she picked, [tree] as Android's folder picker gave it. */
    data class Picked(val tree: String) : Place
}

/** One listing's folder in the gallery, where it is, and the names its copies were given there. */
internal data class Album(val place: Place, val folder: String, val names: List<String>)

internal fun mimeType(name: String) = if (isVideo(name)) "video/mp4" else "image/jpeg"

/** Puts albums in one place on the phone; how depends on the place and the Android version. */
internal interface Albums {
    /** Whether a [folder] with something in it is there already, for a new album to keep out of. */
    fun taken(folder: String): Boolean

    fun has(album: Album): Boolean

    /** Copies [files] in, one per name in [album], all or none; other apps see none of them until every one is whole. */
    fun write(album: Album, files: List<File>)

    /** Deletes [album]'s copies, and any half written when the app was killed, as far as it can. */
    fun delete(album: Album)
}

/**
 * The gallery: Pictures, through Android's MediaStore, or the folder she picked. Which listing has which folder, and
 * where, is kept in the app's preferences, on this phone only; copies already made stay where they are. One call at a time, so asking or removing while a copy is under way waits for it.
 */
class MediaStoreGallery(
    private val context: Context,
    /** The folder she has picked for new copies, as Android's folder picker gave it; null for Pictures. */
    private val pickedFolder: () -> String? = { null },
    /** Tells the phone's galleries of new files, in this order. */
    private val tellGalleries: (List<File>) -> Unit = { scan(context, it) },
) : Gallery {
    private val kept by lazy { context.getSharedPreferences("gallery", Context.MODE_PRIVATE) }

    private fun albumsIn(place: Place): Albums {
        val directory = when (place) {
            Place.Dcim -> Environment.DIRECTORY_DCIM
            Place.Pictures -> Environment.DIRECTORY_PICTURES
            is Place.Picked -> return PickedAlbums(context, Uri.parse(place.tree), tellGalleries)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return FileAlbums(context, directory)
        // Android 10 alone takes no videos in Pictures.
        val noVideos = place == Place.Pictures && Build.VERSION.SDK_INT == Build.VERSION_CODES.Q
        return ScopedAlbums(context, photosIn = directory, videosIn = if (noVideos) Environment.DIRECTORY_MOVIES else directory)
    }

    @Synchronized
    override fun has(id: String): Boolean = album(id)?.let { albumsIn(it.place).has(it) } ?: false

    @Synchronized
    override fun copy(id: String, folder: String, files: List<File>) {
        if (has(id)) return
        // None showing, but a copy cut short by the app being killed leaves half-written files.
        album(id)?.let { albumsIn(it.place).delete(it) }
        // Kept even for a listing whose copies she deleted in her gallery app: she may bring them back from its trash.
        val others = kept.all.keys.filter { it != id }.mapNotNull { album(it)?.folder }
        val place = pickedFolder()?.let(Place::Picked) ?: Place.Pictures
        val albums = albumsIn(place)
        val album = Album(place, freeFolder(folder, others, albums), galleryFileNames(files.map { it.name }))
        // Before the copies are there, so none is ever left with nothing in the app to remove it.
        keep(id, album)
        try {
            albums.write(album, files)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            if (!albums.has(album)) forget(id)
            throw e
        }
    }

    @Synchronized
    override fun remove(id: String) {
        val album = album(id) ?: return
        val albums = albumsIn(album.place)
        albums.delete(album)
        if (albums.has(album)) throw IOException("Couldn't delete every copy in ${album.folder}")
        forget(id)
    }

    /** [folder], numbered if it is one of [others] or already there. */
    private fun freeFolder(folder: String, others: List<String>, albums: Albums): String {
        val taken = others.toMutableList()
        while (true) {
            val free = unusedFolder(folder, taken)
            if (!albums.taken(free)) return free
            taken += free
        }
    }

    /**
     * Listing [id]'s album: its place, the folder, then its file names, a line each (no file name has a line break).
     * Up to version 0.2.0 there was no place, only the folder; a place starts with a slash, which no folder's name has.
     */
    private fun album(id: String): Album? {
        val lines = kept.getString(id, null)?.lines() ?: return null
        val first = lines.first()
        if (!first.startsWith("/")) return Album(Place.Dcim, first, lines.drop(1))
        val place = if (first == PICTURES) Place.Pictures else Place.Picked(first.drop(1))
        return Album(place, lines[1], lines.drop(2))
    }

    private fun keep(id: String, album: Album) {
        val place = when (val place = album.place) {
            Place.Dcim -> emptyList()
            Place.Pictures -> listOf(PICTURES)
            is Place.Picked -> listOf("/${place.tree}")
        }
        val saved = kept.edit().putString(id, (place + album.folder + album.names).joinToString("\n")).commit()
        if (!saved) throw IOException("Couldn't note the gallery folder of listing $id")
    }

    private fun forget(id: String) {
        kept.edit().remove(id).commit()
    }

    private companion object {
        const val PICTURES = "/Pictures"
    }
}
