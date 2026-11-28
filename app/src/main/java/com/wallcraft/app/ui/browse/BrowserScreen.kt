package com.wallcraft.app.ui.browse

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallcraft.app.data.local.CloudCategoryEntity
import com.wallcraft.app.data.local.WallpaperWithState
import com.wallcraft.app.data.local.tagList
import com.wallcraft.app.ui.LocalIsOnline
import com.wallcraft.app.ui.appViewModel
import com.wallcraft.app.ui.components.ConfirmDialog
import com.wallcraft.app.ui.components.EmptyState
import com.wallcraft.app.ui.components.NameDialog
import com.wallcraft.app.ui.components.OfflineBanner
import com.wallcraft.app.ui.components.WallpaperGrid

/**
 * One screen for the cloud gallery, Favorites and a user category: search bar, category
 * chips, a "saved offline" filter and the responsive grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    mode: BrowseMode,
    onOpenWallpaper: (String) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val vm = appViewModel { container, _ -> BrowserViewModel(container, mode) }
    val items by vm.wallpapers.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val selectedCategory by vm.category.collectAsStateWithLifecycle()
    val savedOnly by vm.savedOnly.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val userCategory by vm.userCategory.collectAsStateWithLifecycle()
    val isOnline = LocalIsOnline.current

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val title = when (mode) {
        BrowseMode.Gallery -> "WallCraft"
        BrowseMode.Favorites -> "Favorites"
        is BrowseMode.UserCategory -> userCategory?.name.orEmpty()
    }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (mode is BrowseMode.Gallery) {
                        IconButton(onClick = { vm.refresh() }, enabled = !refreshing) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh gallery")
                        }
                    }
                    if (mode is BrowseMode.UserCategory) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = { menuOpen = false; renaming = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete category") },
                                    onClick = { menuOpen = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            val suggestions = remember(items, categories, query) {
                buildSuggestions(items.orEmpty(), categories, query)
            }
            DockedSearchBar(
                query = query,
                onQueryChange = vm::setQuery,
                onSearch = { searchActive = false },
                active = searchActive,
                onActiveChange = { searchActive = it },
                placeholder = {
                    Text(
                        when (mode) {
                            BrowseMode.Gallery -> "Search wallpapers, tags, categories"
                            BrowseMode.Favorites -> "Search your favorites"
                            is BrowseMode.UserCategory -> "Search this category"
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty() || searchActive) {
                        IconButton(onClick = {
                            if (query.isNotEmpty()) vm.setQuery("") else searchActive = false
                        }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                suggestions.forEach { suggestion ->
                    ListItem(
                        headlineContent = { Text(suggestion.label) },
                        supportingContent = { Text(if (suggestion.isCategory) "Category" else "Tag") },
                        leadingContent = {
                            Icon(
                                if (suggestion.isCategory) Icons.Outlined.Category else Icons.Outlined.Tag,
                                contentDescription = null,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            if (suggestion.isCategory) {
                                vm.setCategory(suggestion.value)
                                vm.setQuery("")
                            } else {
                                vm.setQuery(suggestion.value)
                            }
                            searchActive = false
                        },
                    )
                }
                if (suggestions.isEmpty()) {
                    Text(
                        "Type to search by title, tag, author or category",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            AnimatedVisibility(visible = !isOnline) { OfflineBanner() }

            FilterRow(
                categories = categories,
                selected = selectedCategory,
                savedOnly = savedOnly,
                onSelect = vm::setCategory,
                onToggleSaved = vm::toggleSavedOnly,
            )

            Box(Modifier.weight(1f)) {
                val list = items
                when {
                    list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    list.isEmpty() -> EmptyFor(mode, filtered = query.isNotBlank() || selectedCategory != null || savedOnly)
                    else -> WallpaperGrid(
                        items = list,
                        onOpen = { onOpenWallpaper(it.wallpaper.id) },
                        onToggleFavorite = vm::toggleFavorite,
                    )
                }
                if (refreshing) {
                    LinearProgressIndicator(
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }
            }
        }
    }

    if (renaming) {
        NameDialog(
            title = "Rename category",
            confirmLabel = "Save",
            initial = userCategory?.name.orEmpty(),
            onDismiss = { renaming = false },
            onConfirm = { vm.renameUserCategory(it); renaming = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete \"${userCategory?.name.orEmpty()}\"?",
            body = "The category is removed. Its wallpapers stay in the gallery and your favorites.",
            confirmLabel = "Delete",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                vm.deleteUserCategory()
                onBack?.invoke()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRow(
    categories: List<CloudCategoryEntity>,
    selected: String?,
    savedOnly: Boolean,
    onSelect: (String?) -> Unit,
    onToggleSaved: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item {
            FilterChip(
                selected = savedOnly,
                onClick = onToggleSaved,
                label = { Text("Saved offline") },
                leadingIcon = {
                    Icon(Icons.Filled.DownloadDone, null, Modifier.size(FilterChipDefaults.IconSize))
                },
            )
        }
        item {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("All") })
        }
        items(categories, key = { it.id }) { category ->
            FilterChip(
                selected = selected == category.id,
                onClick = { onSelect(if (selected == category.id) null else category.id) },
                label = { Text(category.name) },
            )
        }
    }
}

@Composable
private fun EmptyFor(mode: BrowseMode, filtered: Boolean) {
    when {
        filtered -> EmptyState(
            Icons.Outlined.ImageSearch,
            "No matches",
            "Try another search term or clear the filters.",
        )
        mode is BrowseMode.Favorites -> EmptyState(
            Icons.Outlined.FavoriteBorder,
            "No favorites yet",
            "Tap the heart on any wallpaper to keep it here for quick access — it's saved for offline too.",
        )
        mode is BrowseMode.UserCategory -> EmptyState(
            Icons.Outlined.CollectionsBookmark,
            "This category is empty",
            "Open a wallpaper and use \"Add to category\" to organize it here.",
        )
        else -> EmptyState(
            Icons.Outlined.ImageSearch,
            "Nothing here yet",
            "Connect to the internet and tap refresh to load the gallery.",
        )
    }
}

private data class Suggestion(val label: String, val value: String, val isCategory: Boolean)

private fun buildSuggestions(
    items: List<WallpaperWithState>,
    categories: List<CloudCategoryEntity>,
    query: String,
): List<Suggestion> {
    val q = query.trim().lowercase()
    val categoryHits = categories
        .filter { q.isEmpty() || it.name.lowercase().contains(q) }
        .map { Suggestion(it.name, it.id, isCategory = true) }
    val tagHits = items.asSequence()
        .flatMap { it.wallpaper.tagList() }
        .groupingBy { it.lowercase() }
        .eachCount()
        .entries
        .filter { q.isEmpty() || it.key.contains(q) }
        .sortedByDescending { it.value }
        .take(6)
        .map { Suggestion("#${it.key}", it.key, isCategory = false) }
    return (categoryHits.take(4) + tagHits).take(8)
}
