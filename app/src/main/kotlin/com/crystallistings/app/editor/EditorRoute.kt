package com.crystallistings.app.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crystallistings.app.ListingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * The crop editor on listing [id]'s photo [name]: reads it, and saves her edit over it through [viewModel].
 * [onDone] once it is saved or kept as it is.
 */
@Composable
fun EditorRoute(viewModel: ListingsViewModel, id: String, name: String, onDone: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<File?>(null) }
    var photo by remember { mutableStateOf<EditorPhoto?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(id, name) {
        val found = viewModel.photoFiles(id).firstOrNull { it.name == name }
        val named = viewModel.editorTitle(id, name)
        // Gone meanwhile (deleted, or the listing removed): nothing to edit.
        if (found == null || named == null) {
            onDone()
            return@LaunchedEffect
        }
        title = named
        file = found
        photo = viewModel.openPhoto(found)
        failed = photo == null
    }

    Box(Modifier.fillMaxSize()) {
        EditorScreen(
            title = title,
            photo = photo,
            failed = failed,
            saving = saving,
            onSave = { edit ->
                val target = file ?: return@EditorScreen
                saving = true
                // Main thread: Compose state and navigation are touched once it is saved.
                scope.launch(Dispatchers.Main.immediate) {
                    if (viewModel.saveEdit(id, target, edit)) {
                        onDone()
                    } else {
                        saving = false
                        snackbar.showSnackbar("Couldn't save that photo. Try again.")
                    }
                }
            },
            onKeep = onDone,
            detail = { view -> file?.let { viewModel.photoDetail(it, view) } },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp))
    }
}
