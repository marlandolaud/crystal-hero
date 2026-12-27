package com.crystallistings.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val viewModel: ListingsViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as CrystalApplication
                ListingsViewModel(
                    app.listings,
                    sendToShare = app.sendToShare,
                    shareFiles = app::shareFiles,
                    purchases = app.purchases,
                    gallery = app.gallery,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CrystalTheme {
                CrystalApp(viewModel)
            }
        }
    }
}
