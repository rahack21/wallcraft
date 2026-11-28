package com.wallcraft.app.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.wallcraft.app.AppContainer
import com.wallcraft.app.data.local.UserCategoryWithCount
import com.wallcraft.app.ui.appViewModel
import com.wallcraft.app.ui.components.ConfirmDialog
import com.wallcraft.app.ui.components.EmptyState
import com.wallcraft.app.ui.components.NameDialog
import com.wallcraft.app.ui.components.rememberImageRequest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CategoriesViewModel(container: AppContainer) : ViewModel() {
    private val repository = container.repository

    val categories: StateFlow<List<UserCategoryWithCount>?> = repository.observeUserCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(name: String) = viewModelScope.launch { repository.createUserCategory(name) }
    fun rename(id: Long, name: String) = viewModelScope.launch { repository.renameUserCategory(id, name) }
    fun delete(id: Long) = viewModelScope.launch { repository.deleteUserCategory(id) }
}

/** The user's own categories for organizing their wallpaper collection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onOpenCategory: (Long) -> Unit) {
    val vm = appViewModel { container, _ -> CategoriesViewModel(container) }
    val categories by vm.categories.collectAsStateWithLifecycle()

    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<UserCategoryWithCount?>(null) }
    var deleting by remember { mutableStateOf<UserCategoryWithCount?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("My categories") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New category") },
            )
        },
    ) { padding ->
        val list = categories
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> EmptyState(
                    Icons.Outlined.CollectionsBookmark,
                    "Organize your collection",
                    "Create categories like \"Dark & moody\" or \"Lock screen\", then add wallpapers to them from the preview screen.",
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list, key = { it.category.id }) { item ->
                        CategoryCard(
                            item = item,
                            onClick = { onOpenCategory(item.category.id) },
                            onRename = { renaming = item },
                            onDelete = { deleting = item },
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "New category",
            confirmLabel = "Create",
            onDismiss = { creating = false },
            onConfirm = { vm.create(it); creating = false },
        )
    }
    renaming?.let { target ->
        NameDialog(
            title = "Rename category",
            confirmLabel = "Save",
            initial = target.category.name,
            onDismiss = { renaming = null },
            onConfirm = { vm.rename(target.category.id, it); renaming = null },
        )
    }
    deleting?.let { target ->
        ConfirmDialog(
            title = "Delete \"${target.category.name}\"?",
            body = "The category is removed. Its wallpapers stay in the gallery and your favorites.",
            confirmLabel = "Delete",
            onDismiss = { deleting = null },
            onConfirm = { vm.delete(target.category.id); deleting = null },
        )
    }
}

@Composable
private fun CategoryCard(
    item: UserCategoryWithCount,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    ElevatedCard(onClick = onClick, shape = MaterialTheme.shapes.large) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .background(MaterialTheme.colorScheme.secondaryContainer)
        ) {
            if (item.coverUrl != null) {
                AsyncImage(
                    model = rememberImageRequest(item.coverUrl),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp),
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))
                    )
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Text(
                    item.category.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (item.itemCount == 1) "1 wallpaper" else "${item.itemCount} wallpapers",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Category options", tint = Color.White)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
    }
}
