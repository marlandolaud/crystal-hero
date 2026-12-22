package com.crystallistings.app.money

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.Clock

/** Integration: the Money view model over purchases kept in a real (temporary) folder. */
@RunWith(AndroidJUnit4::class)
class MoneyViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val form = PurchaseForm(date = "2026-11-28", itemCost = "180", pieces = "30")

    @Test
    fun aReceiptAndroidNoLongerLetsTheAppReadIsSaidRatherThanCrashing() = runBlocking {
        // After Android restores the app, the picker's permission to read what she picked is gone.
        val purchases = Purchases(folder.root, Clock.systemUTC())
        val money = MoneyViewModel(
            purchases,
            receiptFrom = { Receipt("jpg") { throw SecurityException("No permission to read $it") } },
            io = Dispatchers.Unconfined,
        )

        val result = money.add(form, Uri.parse("content://media/picker/0/1"))

        assertNull(result)
        assertEquals(emptyList<Any>(), purchases.all())
    }
}
