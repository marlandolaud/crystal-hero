package com.crystallistings.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * SharedPreferences encrypted with a key kept in the Android Keystore, for the Samba password. The Keystore isn't
 * there on the JVM, so this is checked on a device (SettingsDeviceTest).
 */
@Suppress("DEPRECATION") // EncryptedSharedPreferences is deprecated but still the spec's choice for credentials.
fun encryptedPrefs(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
    context,
    "secrets",
    MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
)
