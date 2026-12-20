package com.crystallistings.app

import android.app.Application
import android.content.Context
import com.crystallistings.app.camera.CameraXCamera
import com.crystallistings.app.camera.ListingCamera
import com.crystallistings.app.camera.VideoSettings
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import androidx.room.Room
import com.crystallistings.app.listing.ListingDatabase
import com.crystallistings.app.listing.RoomListingIndex
import com.crystallistings.domain.Listings
import java.io.File
import java.time.Clock

class CrystalApplication : Application(), ImageLoaderFactory {
    /** Listings live in app-private storage (never the camera roll), indexed in Room. */
    val listings: Listings by lazy {
        val db = Room.databaseBuilder(this, ListingDatabase::class.java, "listing-index.db").build()
        Listings(
            root = File(filesDir, "Crystals"),
            index = RoomListingIndex(db.listings()),
            clock = Clock.systemDefaultZone(),
        )
    }

    /** Makes the camera for one visit to the camera screen: CameraX. Replaceable so JVM tests can use a fake. */
    var cameraFactory: (Context) -> ListingCamera = ::CameraXCamera

    /** The camera's video quality setting. */
    val videoSettings: VideoSettings by lazy { VideoSettings(getSharedPreferences("camera", MODE_PRIVATE)) }

    /** Coil, able to draw a video's thumbnail from one of its frames as well as photos. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.build()
}
