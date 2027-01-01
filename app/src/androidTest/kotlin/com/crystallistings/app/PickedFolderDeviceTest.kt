package com.crystallistings.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.crystallistings.app.gallery.GalleryFolder
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.GalleryFolderUnusable
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** The folder these tests pick, made for them in Pictures. */
private const val SHOP = "CrystalTestShop"
private const val SHOP_PATH = "/sdcard/Pictures/$SHOP"

/**
 * UI test on a device or emulator: a folder picked in Android's own folder picker, and copies in it, as another app
 * (the shell) sees them through the phone's real MediaStore.
 */
@RunWith(AndroidJUnit4::class)
class PickedFolderDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val photoBytes = ByteArray(4_096) { (it % 251).toByte() }
    private val videoBytes = ByteArray(512 * 1024) { (it * 7 % 253).toByte() }
    private lateinit var id: String

    /** Runs [command] as the shell: its words are split at spaces, and nothing is quoted. */
    private fun shell(command: String): ByteArray =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }

    private fun shellText(command: String) = String(shell(command))

    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            shell("mkdir $SHOP_PATH")
            id = (app.listings.create(ListingForm("Quartz point", "Clear quartz from Arkansas", "24")) as SaveResult.Saved)
                .listing.id
            app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(photoBytes) })
            app.listings.addVideo(id, app.listings.newCapture(id, Shot.Video).apply { writeBytes(videoBytes) })
        }

        override fun after() = clear()

        private fun clear() {
            app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            encryptedPrefs(app).edit().clear().commit()
            File(app.filesDir, "Crystals").deleteRecursively()
            shell("rm -rf $SHOP_PATH")
            clearGallery(app)
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(20_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        waitFor(hasText(text) and isEnabled())
        compose.onNode(hasText(text)).performScrollTo().performClick()
    }

    /** Taps what says [text], whatever its case, in another app's window. */
    private fun tapOutside(text: String) {
        fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> =
            sequenceOf(this) + (0 until childCount).asSequence().mapNotNull { getChild(it) }.flatMap { it.all() }
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            val found = automation.rootInActiveWindow?.all()?.firstOrNull { it.text?.toString().equals(text, ignoreCase = true) }
            val button = generateSequence(found) { it.parent }.firstOrNull { it.isClickable && it.isEnabled }
            if (button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            Thread.sleep(200)
        }
        throw AssertionError("Nothing says $text")
    }

    /** Picks the shop folder in Settings, then goes back to Listings. */
    private fun pickTheShop() {
        waitFor(hasContentDescription("Settings"))
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Gallery folder")
        tapOutside(SHOP)
        tapOutside("Use this folder")
        tapOutside("Allow")
        waitFor(hasText("Pictures/$SHOP"))
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        waitFor(hasText("Quartz point"))
    }

    private class Seen(val id: String, val path: String, val type: String, val modified: Long)

    /** The files in the shop folder that another app finds in MediaStore, by path. */
    private fun seen(): List<Seen> {
        val columns = listOf("_id", "relative_path", "_display_name", "mime_type", "date_modified", "media_type")
        val rows = shellText("content query --uri content://media/external/file --projection ${columns.joinToString(":")}")
        return Regex("_id=(\\d+), relative_path=(.*?), _display_name=(.*?), mime_type=(.*?), date_modified=(\\d+), media_type=(\\d)").findAll(rows)
            .map { it.groupValues }
            .filter { it[2].startsWith("Pictures/$SHOP/") && it[6] in setOf("1", "3") }
            .map { Seen(it[1], it[2] + it[3], it[4], it[5].toLong()) }
            .sortedBy { it.path }.toList()
    }

    @Test
    fun aListingsPhotoAndVideoGoIntoThePickedFolderForOtherAppsToSeeAndComeOutAgain() {
        pickTheShop()
        compose.onNode(hasText("Quartz point")).performClick()
        tap("Copy images to gallery")
        waitFor(hasText("Remove images from gallery"))

        val album = "Pictures/$SHOP/${LocalDate.now()} Clear quartz from Arkansas"
        val copies = seen()
        assertEquals(listOf("$album/01.jpg" to "image/jpeg", "$album/02.mp4" to "video/mp4"), copies.map { it.path to it.type })
        assertArrayEquals(photoBytes, shell("content read --uri content://media/external/file/${copies[0].id}"))
        assertArrayEquals(videoBytes, shell("content read --uri content://media/external/file/${copies[1].id}"))
        assertTrue(copies[0].modified >= copies[1].modified)

        tap("Remove images from gallery")
        waitFor(hasText("Copy images to gallery"))

        assertEquals(emptyList<String>(), seen().map { it.path })
        assertEquals("", shellText("ls -A $SHOP_PATH"))
    }

    @Test
    fun aFolderNamedInAnyScriptIsFoundAgainAndTwoListingsNeverShareIt() {
        pickTheShop()
        val files = app.listings.photoFiles(id)
        val name = "2026-12-27 Cuarzo rosé 水晶 💎 👩‍🔬"
        app.gallery.copy(id, name, files)
        app.gallery.copy("other", name, files)

        assertEquals(4, seen().size)
        assertEquals(2, seen().map { it.path.substringBeforeLast('/') }.distinct().size)
        app.gallery.remove(id)
        assertFalse(app.gallery.has(id))
        assertTrue(app.gallery.has("other"))
        assertEquals(2, seen().size)
    }

    @Test
    fun copiesInTheTrashOfHerGalleryAppAreNotInTheGalleryAndRemovingLeavesThemThere() {
        pickTheShop()
        app.gallery.copy(id, "Quartz", app.listings.photoFiles(id))
        seen().forEach { shell("content update --uri content://media/external/file/${it.id} --bind is_trashed:i:1") }
        fun trashed() = shellText("ls -A $SHOP_PATH/Quartz").lines().count { it.startsWith(".trashed-") }
        assertEquals(2, trashed())

        assertFalse(app.gallery.has(id))
        app.gallery.remove(id)

        assertEquals(2, trashed())
    }

    @Test
    fun onceThePickedFolderIsGoneNothingIsCopiedAndTheListingHasNoCopies() {
        pickTheShop()
        val files = app.listings.photoFiles(id)
        app.gallery.copy(id, "Quartz", files)
        shell("rm -rf $SHOP_PATH")

        assertFalse(app.gallery.has(id))
        app.gallery.remove(id)
        assertThrows(GalleryFolderUnusable::class.java) { app.gallery.copy(id, "Quartz", files) }
        assertEquals(0, galleryCopies(app).size)
    }

    @Test
    fun aFolderInsideOneWithANomediaFileIsRefused() {
        val stones = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Pictures/$SHOP/Stones")
        shell("mkdir $SHOP_PATH/Stones")
        shell("touch $SHOP_PATH/.nomedia")

        assertNotNull(GalleryFolder(app, app.settings).pick(stones))
        assertNull(app.settings.galleryFolder)
    }
}
