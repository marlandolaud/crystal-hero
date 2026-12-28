package com.crystallistings.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Integration: what the app asks Android for, from the merged manifest. */
@RunWith(AndroidJUnit4::class)
class ManifestTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theAppNeverAsksForTheMicrophoneOrWhereSheIs() {
        // The merged manifest's: the app's own permissions, and any a library adds.
        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()

        val unwanted = requested.filter { it.endsWith("RECORD_AUDIO") || it.contains("LOCATION") }

        assertEquals(emptyList<String>(), unwanted)
    }

    @Test
    fun theAppMayUseTheNetworkToReachTheShare() {
        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()

        assertTrue(requested.toList().toString(), Manifest.permission.INTERNET in requested)
    }

    @Test
    fun storageIsOnlyAskedForOnAndroid9AndEarlierWhereCopyingToTheGalleryNeedsIt() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        val storage = Regex("<uses-permission[^>]*STORAGE[^>]*>").findAll(manifest).map { it.value }.toList()

        assertTrue(storage.toString(), storage.single().contains("android:maxSdkVersion=\"28\""))
        assertTrue(storage.toString(), storage.single().contains("WRITE_EXTERNAL_STORAGE"))
    }
}
