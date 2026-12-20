package com.crystallistings.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.crystallistings.domain.listingsView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CrystalTheme {
                // Listings are stored from ticket 02 on; until then there are none.
                ListingsScreen(listingsView(emptyList()), onNewListing = {})
            }
        }
    }
}
