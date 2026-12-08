package com.jiitsphere.app.materials

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jiitsphere.app.core.JiitService
import com.jiitsphere.app.core.Material
import com.jiitsphere.app.ui.EmptyState
import com.jiitsphere.app.ui.ErrorState
import com.jiitsphere.app.ui.LoadView
import com.jiitsphere.app.ui.Pill
import com.jiitsphere.app.ui.Refreshable
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialsScreen(service: JiitService, modifier: Modifier = Modifier) {
    val model: MaterialsViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MaterialsViewModel(service) as T
    })
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf(model.filters.search) }
    var showFilters by remember { mutableStateOf(false) }
    var loadingId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pdf by remember { mutableStateOf<Opened.Pdf?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun open(item: Material) {
        scope.launch {
            loadingId = item.id
            try {
                val file = MaterialOpener.fetch(context, item)
                (MaterialOpener.open(context, item, file) as? Opened.Pdf)?.let { pdf = it }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not open the file."
            } finally {
                loadingId = null
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Study Material", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                IconButton({ showFilters = true }, Modifier.testTag("filters")) {
                    Icon(Icons.Outlined.FilterList, "Filters", tint = if (model.filters.activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
            OutlinedTextField(
                search, { search = it; if (it.isEmpty() && model.filters.search.isNotEmpty()) model.update { copy(search = "") } },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("search"),
                placeholder = { Text("Search notes, papers, subjects", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton({ search = ""; model.update { copy(search = "") } }) { Icon(Icons.Outlined.Close, "Clear search") } },
                singleLine = true,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { model.update { copy(search = search) }; keyboard?.hide() }),
            )
            if (!model.filters.isEmpty) ActiveFilters(model) { search = "" }
            LoadView(model.state, { model.load() }) {
                Refreshable({ model.load() }) {
                    val listState = rememberLazyListState()
                    val nearEnd by remember { derivedStateOf { listState.layoutInfo.let { it.visibleItemsInfo.lastOrNull()?.index ?: 0 } >= model.items.size - 4 } }
                    LaunchedEffect(nearEnd, model.items.size) { if (nearEnd && model.items.isNotEmpty()) model.loadMore() }
                    LazyColumn(Modifier.fillMaxSize().testTag("materials-list"), listState) {
                        if (model.items.isEmpty()) item { EmptyState(Icons.Outlined.Search, "No materials found", "Try removing a filter or changing your search.") }
                        items(model.items, key = { it.id }) { item ->
                            MaterialRow(item, loadingId == item.id, Modifier.clickable(enabled = loadingId == null) { open(item) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        if (model.loadingMore) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) } }
                    }
                }
            }
        }
    }

    if (showFilters) FilterSheet(model) { showFilters = false }
    error?.let {
        androidx.compose.material3.AlertDialog(
            { error = null }, { TextButton({ error = null }) { Text("OK") } },
            title = { Text("Could not open file") }, text = { Text(it) },
        )
    }
    pdf?.let { PdfOverlay(it) { pdf = null } }
}

@Composable
private fun PdfOverlay(opened: Opened.Pdf, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { PdfViewer(opened.file, opened.title, onClose) }
    }
}

@Composable
private fun ActiveFilters(model: MaterialsViewModel, onClear: () -> Unit) {
    val f = model.filters
    val chips = listOfNotNull(f.branch, f.year?.let { "Year $it" }, f.semester?.let { "Sem $it" }, f.subject, f.resourceType, f.search.takeIf { it.isNotEmpty() }?.let { "\"$it\"" })
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).androidxHScroll(),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        chips.forEach { Pill(it, MaterialTheme.colorScheme.primary) }
        TextButton({ model.clear(); onClear() }) { Text("Clear") }
    }
}

private fun Modifier.androidxHScroll(): Modifier = composed { horizontalScroll(rememberScrollState()) }

@Composable
private fun MaterialRow(item: Material, loading: Boolean, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(
            when (item.fileType) {
                "pdf" -> Icons.Outlined.PictureAsPdf
                "ppt", "pptx" -> Icons.Outlined.Slideshow
                "doc", "docx" -> Icons.Outlined.Description
                else -> Icons.Outlined.InsertDriveFile
            }, null, Modifier.size(32.dp), MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(item.subject, item.branch, item.semester?.let { "Sem $it" }).filter { it.isNotEmpty() }.joinToString("  "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.resourceType.isNotEmpty()) Pill(item.resourceType)
                item.sizeLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(model: MaterialsViewModel, onDone: () -> Unit) {
    ModalBottomSheet(onDone) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(4.dp)) {
            Text("Filters", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            val f = model.filters
            val o = model.options
            Picker("Branch", f.branch, o.branches, { it }, model::setBranch)
            Picker("Year", f.year, o.years, { "Year $it" }, model::setYear)
            Picker("Semester", f.semester, o.semesters, { "Semester $it" }, model::setSemester)
            Picker("Subject", f.subject, o.subjects, { it }) { v -> model.update { copy(subject = v) } }
            Picker("Type", f.resourceType, o.resourceTypes, { "$it (${o.resourceTypeCounts[it] ?: 0})" }) { v -> model.update { copy(resourceType = v) } }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton({ model.clear() }, enabled = !f.isEmpty) { Text("Clear all", color = if (f.isEmpty) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error) }
                TextButton(onDone) { Text("Done") }
            }
        }
    }
}

@Composable
private fun <V> Picker(title: String, selected: V?, values: List<V>, label: (V) -> String, set: (V?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 14.dp), Arrangement.SpaceBetween) {
            Text(title)
            Text(selected?.let(label) ?: "Any", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false).padding(start = 16.dp))
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Any") }, { set(null); open = false })
            values.forEach { v -> DropdownMenuItem({ Text(label(v)) }, { set(v); open = false }) }
        }
    }
}
