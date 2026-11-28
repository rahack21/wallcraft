package com.wallcraft.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wallcraft.app.AppContainer
import com.wallcraft.app.data.RefreshResult
import com.wallcraft.app.data.WallpaperFilter
import com.wallcraft.app.data.local.CloudCategoryEntity
import com.wallcraft.app.data.local.UserCategoryEntity
import com.wallcraft.app.data.local.WallpaperWithState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which slice of the library a browser screen shows. */
sealed interface BrowseMode {
    data object Gallery : BrowseMode
    data object Favorites : BrowseMode
    data class UserCategory(val id: Long) : BrowseMode
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class BrowserViewModel(
    private val container: AppContainer,
    val mode: BrowseMode,
) : ViewModel() {

    private val repository = container.repository

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _category = MutableStateFlow<String?>(null)
    val category: StateFlow<String?> = _category.asStateFlow()

    private val _savedOnly = MutableStateFlow(false)
    val savedOnly: StateFlow<Boolean> = _savedOnly.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val categories: StateFlow<List<CloudCategoryEntity>> = repository.observeCloudCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userCategory: StateFlow<UserCategoryEntity?> =
        ((mode as? BrowseMode.UserCategory)?.let { repository.observeUserCategory(it.id) } ?: flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** null while the first page loads. */
    val wallpapers: StateFlow<List<WallpaperWithState>?> = combine(
        _query.debounce { if (it.isEmpty()) 0L else 250L }.map { it.trim() }.distinctUntilChanged(),
        _category,
        _savedOnly,
    ) { q, c, saved ->
        WallpaperFilter(
            query = q,
            category = c,
            favoritesOnly = mode is BrowseMode.Favorites,
            savedOnly = saved,
            collectionId = (mode as? BrowseMode.UserCategory)?.id,
        )
    }
        .flatMapLatest { repository.observeWallpapers(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        if (mode is BrowseMode.Gallery) refresh(userInitiated = false)
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setCategory(id: String?) {
        _category.value = id
    }

    fun toggleSavedOnly() {
        _savedOnly.value = !_savedOnly.value
    }

    fun refresh(userInitiated: Boolean = true) {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            val offlineMode = container.settings.settings.first().offlineMode
            if (offlineMode && userInitiated) {
                _messages.emit("Offline mode is on — turn it off in Settings to refresh")
            } else if (!offlineMode) {
                when (val result = repository.refresh()) {
                    is RefreshResult.Success -> if (userInitiated) {
                        _messages.emit(
                            if (result.newCount > 0) "${result.newCount} new wallpapers added"
                            else "Gallery is up to date"
                        )
                    }
                    is RefreshResult.Failed -> if (userInitiated) {
                        _messages.emit("Couldn't reach the gallery — showing cached wallpapers")
                    }
                }
                if (userInitiated) repository.prefetchThumbnails()
            } else if (repository.observeWallpapers(WallpaperFilter()).first().isEmpty()) {
                repository.refresh() // seeds the bundled catalog even in offline mode
            }
            _refreshing.value = false
        }
    }

    fun toggleFavorite(item: WallpaperWithState) {
        viewModelScope.launch {
            val autoSave = container.settings.settings.first().autoSaveFavorites
            repository.toggleFavorite(item, autoSave)
        }
    }

    fun renameUserCategory(name: String) {
        val id = (mode as? BrowseMode.UserCategory)?.id ?: return
        viewModelScope.launch { repository.renameUserCategory(id, name) }
    }

    fun deleteUserCategory() {
        val id = (mode as? BrowseMode.UserCategory)?.id ?: return
        viewModelScope.launch { repository.deleteUserCategory(id) }
    }
}
