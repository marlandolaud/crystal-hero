package com.crystallistings.app.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.SambaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * Integration: the Settings screen's values in SharedPreferences. Robolectric has no Android Keystore, so plain
 * preferences stand in for the encrypted ones here; SettingsDeviceTest checks the real encrypted file.
 */
@RunWith(AndroidJUnit4::class)
class SettingsStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("test-settings", Context.MODE_PRIVATE)
    private val secrets = context.getSharedPreferences("test-secrets", Context.MODE_PRIVATE)

    private fun store() = SettingsStore(prefs, secrets)

    private val samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")

    @Test
    fun theShareIsSetUpOnceItHasAServerAndAShareName() {
        assertFalse(store().shareSetUp)
        store().samba = samba.copy(share = " / ")
        assertFalse(store().shareSetUp)
        store().samba = samba.copy(server = "  ")
        assertFalse(store().shareSetUp)

        store().samba = samba

        assertTrue(store().shareSetUp)
    }

    @Test
    fun askingWhetherTheShareIsSetUpLeavesTheEncryptedPasswordUnopened() {
        store().samba = samba
        var opened = false
        val unopened = SettingsStore(prefs) {
            opened = true
            secrets
        }

        assertTrue(unopened.shareSetUp)
        assertFalse(opened)
        assertEquals("secret", unopened.samba.password)
        assertTrue(opened)
    }

    @Test
    fun beforeAnythingIsSavedTheSettingsAreBlank() {
        assertEquals(SambaSettings(), store().samba)
    }

    @Test
    fun savedSambaSettingsAreReadBackLater() {
        store().samba = samba

        assertEquals(samba, store().samba)
    }

    @Test
    fun thePasswordIsKeptOnlyWithTheSecrets() {
        store().samba = samba

        assertEquals("secret", secrets.all.values.single())
        assertFalse(prefs.all.values.contains("secret"))
    }

    @Test
    fun aClearedFolderStaysCleared() {
        store().samba = samba.copy(folder = "")

        assertEquals("", store().samba.folder)
    }

    @Test
    fun removeFromPhoneAfterUploadIsOffUntilSheTurnsItOn() {
        assertFalse(store().removeAfterUpload)

        store().removeAfterUpload = true

        assertTrue(store().removeAfterUpload)
    }

    @Test
    fun uploadOnlyOnHomeWifiIsOnUntilSheTurnsItOff() {
        assertTrue(store().homeWifiOnly)

        store().homeWifiOnly = false

        assertFalse(store().homeWifiOnly)
    }

    @Test
    fun thereIsNoSalesTaxRateUntilSheSetsOne() {
        assertNull(store().salesTaxRate)
    }

    @Test
    fun theSalesTaxRateIsReadBackLaterAndCanBeCleared() {
        store().salesTaxRate = BigDecimal("8.875")
        assertEquals(BigDecimal("8.875"), store().salesTaxRate)

        store().salesTaxRate = null
        assertNull(store().salesTaxRate)
    }

    @Test
    fun theSalesTaxRateLeavesTheEncryptedPasswordUnopened() {
        val unopened = SettingsStore(prefs) { error("opened the encrypted preferences") }

        unopened.salesTaxRate = BigDecimal("8.25")

        assertEquals(BigDecimal("8.25"), unopened.salesTaxRate)
    }

    @Test
    fun theGalleryFolderIsReadBackLaterAndCanBeForgotten() {
        assertNull(store().galleryFolder)

        store().galleryFolder = "content://storage/tree/primary%3APictures"
        assertEquals("content://storage/tree/primary%3APictures", store().galleryFolder)

        store().galleryFolder = null
        assertNull(store().galleryFolder)
    }
}
