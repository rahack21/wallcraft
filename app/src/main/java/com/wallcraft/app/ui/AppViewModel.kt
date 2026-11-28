package com.wallcraft.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wallcraft.app.AppContainer
import com.wallcraft.app.WallCraftApp

/** True while the user has turned on Offline mode (no network for images). */
val LocalOfflineMode = compositionLocalOf { false }

/** Live connectivity, used to show the offline banner. */
val LocalIsOnline = compositionLocalOf { true }

/** Creates a ViewModel scoped to the current nav destination, with the app container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as WallCraftApp
    return viewModel<VM>(
        factory = viewModelFactory {
            initializer { create(app.container, createSavedStateHandle()) }
        }
    )
}
