package com.crystallistings.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Integration: what the app asks Android for, from the merged manifest. */
@RunWith(AndroidJUnit4::class)
class ManifestTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theAppMayUseTheNetworkToReachTheShare() {
        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()

        assertTrue(requested.toList().toString(), Manifest.permission.INTERNET in requested)
    }
}
