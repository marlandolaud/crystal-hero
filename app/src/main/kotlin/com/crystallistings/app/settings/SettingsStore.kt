package com.crystallistings.app.settings

import android.content.SharedPreferences
import com.crystallistings.domain.SambaSettings
import java.math.BigDecimal

private const val SERVER = "server"
private const val SHARE = "share"
private const val FOLDER = "folder"
private const val USERNAME = "username"
private const val PASSWORD = "password"
private const val REMOVE_AFTER_UPLOAD = "remove_after_upload"
private const val HOME_WIFI_ONLY = "home_wifi_only"
private const val SALES_TAX_RATE = "sales_tax_rate"
private const val GALLERY_FOLDER = "gallery_folder"

/**
 * What she set on the Settings screen, kept between visits. The password is kept only in the encrypted preferences
 * [openSecrets] opens, the first time the password is read or saved.
 */
class SettingsStore(private val prefs: SharedPreferences, openSecrets: () -> SharedPreferences) {

    constructor(prefs: SharedPreferences, secrets: SharedPreferences) : this(prefs, { secrets })

    private val secrets by lazy(openSecrets)

    /** Whether she has entered a server and a share, so there is somewhere to send to. Reads no password. */
    val shareSetUp: Boolean
        get() {
            val samba = SambaSettings(
                server = prefs.getString(SERVER, null).orEmpty(),
                share = prefs.getString(SHARE, null).orEmpty(),
            ).tidied()
            return samba.server.isNotEmpty() && samba.share.isNotEmpty()
        }

    var samba: SambaSettings
        get() {
            val blank = SambaSettings()
            return SambaSettings(
                server = prefs.getString(SERVER, null) ?: blank.server,
                share = prefs.getString(SHARE, null) ?: blank.share,
                folder = prefs.getString(FOLDER, null) ?: blank.folder,
                username = prefs.getString(USERNAME, null) ?: blank.username,
                password = secrets.getString(PASSWORD, null) ?: blank.password,
            )
        }
        set(value) {
            prefs.edit()
                .putString(SERVER, value.server)
                .putString(SHARE, value.share)
                .putString(FOLDER, value.folder)
                .putString(USERNAME, value.username)
                .apply()
            secrets.edit().putString(PASSWORD, value.password).apply()
        }

    /** Whether a listing's phone copy goes as soon as every file is verified on the share. Off until she turns it on. */
    var removeAfterUpload: Boolean
        get() = prefs.getBoolean(REMOVE_AFTER_UPLOAD, false)
        set(value) = prefs.edit().putBoolean(REMOVE_AFTER_UPLOAD, value).apply()

    /** Whether uploads wait for Wi-Fi rather than use mobile data. On until she turns it off. */
    var homeWifiOnly: Boolean
        get() = prefs.getBoolean(HOME_WIFI_ONLY, true)
        set(value) = prefs.edit().putBoolean(HOME_WIFI_ONLY, value).apply()

    /** Her sales tax rate in percent, like 8.25; null until she sets one. */
    var salesTaxRate: BigDecimal?
        get() = prefs.getString(SALES_TAX_RATE, null)?.toBigDecimal()
        set(value) = prefs.edit().putString(SALES_TAX_RATE, value?.toPlainString()).apply()

    /** The folder she picked for gallery copies, as Android's folder picker gave it; null for Pictures. */
    var galleryFolder: String?
        get() = prefs.getString(GALLERY_FOLDER, null)
        set(value) = prefs.edit().putString(GALLERY_FOLDER, value).apply()
}
