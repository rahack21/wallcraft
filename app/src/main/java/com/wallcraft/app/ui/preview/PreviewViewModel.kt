package com.wallcraft.app.ui.preview

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wallcraft.app.AppContainer
import com.wallcraft.app.data.local.UserCategoryWithCount
import com.wallcraft.app.data.local.WallpaperWithState
import com.wallcraft.app.util.ShareTarget
import com.wallcraft.app.util.WallpaperSetter
import com.wallcraft.app.util.WallpaperTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface PreviewEvent {
    data class Message(val text: String) : PreviewEvent
    data class Share(val uri: Uri, val target: ShareTarget, val caption: String) : PreviewEvent
}

class PreviewViewModel(
    private val container: AppContainer,
    private val id: String,
) : ViewModel() {

    private val repository = container.repository

    val item: StateFlow<WallpaperWithState?> = repository.observeWallpaper(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val userCategories: StateFlow<List<UserCategoryWithCount>> = repository.observeUserCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memberOf: StateFlow<Set<Long>> = repository.observeUserCategoryIdsFor(id)
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Label of the running long task, or null. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound.asStateFlow()

    private val _events = MutableSharedFlow<PreviewEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PreviewEvent> = _events.asSharedFlow()

    init {
        // Opened from a push notification before the catalog synced: fetch it first.
        viewModelScope.launch {
            if (repository.getWallpaper(id) == null) {
                repository.refresh()
                if (repository.getWallpaper(id) == null) _notFound.value = true
            }
        }
    }

    private fun message(text: String) = _events.tryEmit(PreviewEvent.Message(text))

    private fun runBusy(label: String, block: suspend (WallpaperWithState) -> Unit) {
        val current = item.value ?: return
        if (_busy.value != null) return
        viewModelScope.launch {
            _busy.value = label
            try {
                block(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Something went wrong")
            } finally {
                _busy.value = null
            }
        }
    }

    fun toggleFavorite() {
        val current = item.value ?: return
        viewModelScope.launch {
            val autoSave = container.settings.settings.first().autoSaveFavorites
            repository.toggleFavorite(current, autoSave)
            message(
                when {
                    current.isFavorite -> "Removed from favorites"
                    autoSave -> "Added to favorites and saved for offline"
                    else -> "Added to favorites"
                }
            )
        }
    }

    fun toggleOffline() = runBusy("Saving for offline…") { current ->
        if (current.localPath != null) {
            repository.removeOffline(current.wallpaper.id)
            message("Removed from offline storage")
        } else {
            repository.saveOffline(current.wallpaper)
            message("Saved — available without internet")
        }
    }

    fun setWallpaper(target: WallpaperTarget) = runBusy("Applying wallpaper…") { current ->
        val bitmap = repository.loadFullBitmap(current)
            ?: throw IOException("Couldn't load the image — check your connection")
        WallpaperSetter.apply(container.appContext, bitmap, target)
        message("Wallpaper set on ${target.label}")
    }

    fun share(target: ShareTarget) = runBusy("Preparing image…") { current ->
        val file = repository.prepareShareFile(current)
        val uri = container.imageStore.uriFor(file)
        _events.emit(
            PreviewEvent.Share(uri, target, "\"${current.wallpaper.title}\" — wallpaper from WallCraft")
        )
    }

    fun saveToGallery() = runBusy("Saving to gallery…") { current ->
        val file = repository.prepareShareFile(current)
        container.imageStore.saveToGallery(file, "WallCraft_${current.wallpaper.id}")
        message("Saved to Pictures/WallCraft")
    }

    fun setInCategory(categoryId: Long, included: Boolean) {
        viewModelScope.launch { repository.setInUserCategory(categoryId, id, included) }
    }

    fun createCategoryAndAdd(name: String) {
        viewModelScope.launch {
            val newId = repository.createUserCategory(name)
            repository.setInUserCategory(newId, id, true)
            message("Added to \"$name\"")
        }
    }
}
