package com.crystallistings.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val viewModel: ListingsViewModel by viewModels {
        viewModelFactory { initializer { ListingsViewModel((application as CrystalApplication).listings) } }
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
