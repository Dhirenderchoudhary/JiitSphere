package com.jiitsphere.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jiitsphere.app.core.Load
import kotlinx.coroutines.launch

@Composable
fun <T> LoadView(state: Load<T>, retry: suspend () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        Load.Idle, Load.Loading -> Box(Modifier.fillMaxSize().testTag("loading"), Alignment.Center) { CircularProgressIndicator() }
        is Load.Failed -> ErrorState(state.message, retry)
        is Load.Loaded -> content(state.value)
    }
}

@Composable
fun ErrorState(message: String, retry: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.ErrorOutline, null, Modifier.padding(bottom = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Something went wrong", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(message, Modifier.padding(vertical = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = { scope.launch { retry() } }) { Text("Try again") }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (message != null) Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(14.dp), MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
fun Pill(text: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    Text(
        text, modifier.background(tint.copy(alpha = 0.15f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp),
        tint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

@Composable
fun LabeledRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
        Text(value.ifEmpty { "None" }, textAlign = TextAlign.End, fontWeight = if (bold) FontWeight.SemiBold else null, modifier = Modifier.weight(1f, false))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(onRefresh: suspend () -> Unit, content: @Composable () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PullToRefreshBox(busy, { scope.launch { busy = true; try { onRefresh() } finally { busy = false } } }) { content() }
}

@Composable
fun ScreenList(onRefresh: suspend () -> Unit, content: LazyListScope.() -> Unit) {
    Refreshable(onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

fun Double.trimmed(): String = if (this % 1.0 == 0.0) toInt().toString() else "%.2f".format(this)
