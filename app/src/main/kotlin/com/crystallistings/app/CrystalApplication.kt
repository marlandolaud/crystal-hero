package com.crystallistings.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.crystallistings.app.camera.CameraXCamera
import com.crystallistings.app.camera.ListingCamera
import com.crystallistings.app.camera.VideoSettings
import com.crystallistings.app.gallery.MediaStoreGallery
import com.crystallistings.app.money.receiptJpeg
import com.crystallistings.app.player.ExoVideoPlayer
import com.crystallistings.app.player.VideoPlayer
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.app.sync.SendPurchase
import com.crystallistings.app.sync.SendReport
import com.crystallistings.app.sync.SendToShare
import com.crystallistings.domain.Gallery
import com.crystallistings.domain.RemoteFiles
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import com.crystallistings.domain.ShareUpload
import androidx.work.Configuration
import androidx.work.WorkManager
import com.crystallistings.smb.JcifsShare
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import androidx.room.Room
import com.crystallistings.app.listing.ListingDatabase
import com.crystallistings.app.listing.RoomListingIndex
import com.crystallistings.domain.Listings
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.YearEndReports
import java.io.File
import java.time.Clock

class CrystalApplication : Application(), ImageLoaderFactory, Configuration.Provider {
    /** WorkManager starts when first used, with its defaults, rather than at app start-up. */
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    /** Listings live in app-private storage (never the camera roll), indexed in Room. */
    val listings: Listings by lazy {
        val db = Room.databaseBuilder(this, ListingDatabase::class.java, "listing-index.db")
            // The folders are the source of truth: an index from an older version is dropped, then rebuilt from them.
            .fallbackToDestructiveMigration()
            .build()
        Listings(
            root = File(filesDir, "Crystals"),
            index = RoomListingIndex(db.listings()),
            clock = Clock.systemDefaultZone(),
            pieceCost = { purchases.get(it)?.costPerPiece },
        )
    }

    /** Bulk purchases, each a folder in app-private storage, beside (not among) the listings. */
    val purchases: Purchases by lazy { Purchases(File(filesDir, "Purchases"), Clock.systemDefaultZone()) }

    /** Makes the camera for one visit to the camera screen: CameraX. Replaceable so JVM tests can use a fake. */
    var cameraFactory: (Context) -> ListingCamera = ::CameraXCamera

    /** Makes the player for one visit to the player screen: ExoPlayer. Replaceable so JVM tests can use a fake. */
    var playerFactory: (Context) -> VideoPlayer = ::ExoVideoPlayer

    /** The camera's video quality setting. */
    val videoSettings: VideoSettings by lazy { VideoSettings(getSharedPreferences("camera", MODE_PRIVATE)) }

    /** Opens the encrypted preferences the Samba password is kept in. Replaceable: the JVM has no Android Keystore. */
    var secretPrefsFactory: (Context) -> SharedPreferences = ::encryptedPrefs

    /** The Settings screen's values. */
    val settings: SettingsStore by lazy {
        SettingsStore(getSharedPreferences("settings", MODE_PRIVATE)) { secretPrefsFactory(this) }
    }

    /** The home Samba share. Replaceable so JVM tests can use a fake. */
    var sambaShare: SambaShare = JcifsShare()

    /** Opens the files on the share listings are sent to. Replaceable so JVM tests can use a fake. */
    var remoteFiles: (SambaSettings) -> RemoteFiles = { JcifsShare().files(it) }

    /** The phone's gallery, where listings' copies go. Replaceable so JVM tests can use a fake. */
    var gallery: Gallery = MediaStoreGallery(this, pickedFolder = { settings.galleryFolder })

    /** The files on the share, with the Samba settings as they are now; null if the share isn't set up yet. */
    fun shareFiles(): RemoteFiles? {
        val samba = settings.samba.tidied()
        return if (samba.server.isEmpty() || samba.share.isEmpty()) null else remoteFiles(samba)
    }

    /** Sends a listing's files to the share, for the background job. */
    val shareUpload: ShareUpload by lazy { ShareUpload(listings, Clock.systemDefaultZone()) }

    /** Queues listings to be sent to the share, in the background. */
    val sendToShare: SendToShare by lazy { SendToShare(WorkManager.getInstance(this)) { settings } }

    /** Year-end reports, each year's CSV and PDF kept in app-private storage before they are shared and sent. */
    val yearEndReports: YearEndReports by lazy {
        YearEndReports(File(filesDir, "Reports"), listings, purchases, Clock.systemDefaultZone(), ::receiptJpeg)
    }

    /** Queues year-end reports to be sent to the share, in the background. */
    val sendReport: SendReport by lazy { SendReport(WorkManager.getInstance(this)) { settings } }

    /** Queues bulk purchases to be sent to the share's Purchases folder, in the background. */
    val sendPurchase: SendPurchase by lazy { SendPurchase(WorkManager.getInstance(this)) { settings } }

    /** Coil, able to draw a video's thumbnail from one of its frames as well as photos. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.build()
}
