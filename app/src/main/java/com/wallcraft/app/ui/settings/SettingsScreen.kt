package com.wallcraft.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wallcraft.app.AppContainer
import com.wallcraft.app.BuildConfig
import com.wallcraft.app.data.AppSettings
import com.wallcraft.app.data.ThemeMode
import com.wallcraft.app.notifications.PushService
import com.wallcraft.app.notifications.SyncWorker
import com.wallcraft.app.ui.appViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val settingsRepo = container.settings

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val offlineBytes: StateFlow<Long> = container.repository.observeOfflineBytes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    init {
        refreshCacheSize()
    }

    private fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheBytes.value = withContext(Dispatchers.IO) { container.imageStore.imageCacheBytes() }
        }
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setDynamicColor(on: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColor(on) }
    fun setOfflineMode(on: Boolean) = viewModelScope.launch { settingsRepo.setOfflineMode(on) }
    fun setAutoSave(on: Boolean) = viewModelScope.launch { settingsRepo.setAutoSaveFavorites(on) }

    fun setNotifications(on: Boolean) = viewModelScope.launch {
        settingsRepo.setNotificationsEnabled(on)
        PushService.setSubscribed(container.appContext, on)
    }

    fun clearCache() = viewModelScope.launch {
        withContext(Dispatchers.IO) { container.imageStore.clearImageCache() }
        refreshCacheSize()
    }

    fun checkForUpdates() = SyncWorker.runOnce(container.appContext)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val vm = appViewModel { container, _ -> SettingsViewModel(container) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val offlineBytes by vm.offlineBytes.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.setNotifications(granted)
        if (!granted) scope.launch { snackbar.showSnackbar("Allow notifications in system settings to get alerts") }
    }

    fun onNotificationsChanged(enabled: Boolean) {
        val needsPermission = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else vm.setNotifications(enabled)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            item { SectionHeader("Appearance") }
            item {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text("Dark mode is easier on the eyes at night") },
                    leadingContent = { Icon(Icons.Outlined.DarkMode, contentDescription = null) },
                )
                SingleChoiceSegmentedButtonRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 56.dp, end = 16.dp, bottom = 8.dp)
                ) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { vm.setTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
            }
            item {
                val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                SwitchItem(
                    icon = Icons.Outlined.Palette,
                    title = "Dynamic color",
                    body = if (supported) "Match app colors to your current wallpaper" else "Requires Android 12 or newer",
                    checked = settings.dynamicColor && supported,
                    enabled = supported,
                    onChange = { vm.setDynamicColor(it) },
                )
            }

            item { SectionHeader("Offline") }
            item {
                SwitchItem(
                    icon = Icons.Outlined.CloudOff,
                    title = "Offline mode",
                    body = "Use only cached and saved wallpapers — no mobile data",
                    checked = settings.offlineMode,
                    onChange = { vm.setOfflineMode(it) },
                )
            }
            item {
                SwitchItem(
                    icon = Icons.Outlined.DownloadForOffline,
                    title = "Save favorites offline",
                    body = "Download a full-quality copy whenever you favorite a wallpaper",
                    checked = settings.autoSaveFavorites,
                    onChange = { vm.setAutoSave(it) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Saved for offline") },
                    supportingContent = { Text(Formatter.formatShortFileSize(context, offlineBytes)) },
                    leadingContent = { Icon(Icons.Outlined.DownloadForOffline, contentDescription = null) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Image cache") },
                    supportingContent = {
                        Text("${Formatter.formatShortFileSize(context, cacheBytes)} · speeds up loading")
                    },
                    leadingContent = { Icon(Icons.Outlined.Storage, contentDescription = null) },
                    trailingContent = { TextButton(onClick = { vm.clearCache() }) { Text("Clear") } },
                )
            }

            item { SectionHeader("Notifications") }
            item {
                SwitchItem(
                    icon = Icons.Outlined.Notifications,
                    title = "New wallpaper alerts",
                    body = "Get notified when fresh wallpapers are added",
                    checked = settings.notificationsEnabled,
                    onChange = ::onNotificationsChanged,
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Check for new wallpapers") },
                    supportingContent = { Text("The gallery also syncs automatically every few hours") },
                    leadingContent = { Icon(Icons.Outlined.Sync, contentDescription = null) },
                    modifier = Modifier.clickable {
                        vm.checkForUpdates()
                        scope.launch { snackbar.showSnackbar("Checking for new wallpapers…") }
                    },
                )
            }

            item { SectionHeader("About") }
            item {
                ListItem(
                    headlineContent = { Text("WallCraft") },
                    supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}") },
                    leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchItem(
    icon: ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onChange,
        ),
    )
}
