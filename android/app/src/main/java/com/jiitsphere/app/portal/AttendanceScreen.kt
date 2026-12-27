package com.jiitsphere.app.portal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jiitsphere.app.core.ApiError
import com.jiitsphere.app.core.AttendanceDay
import com.jiitsphere.app.core.AttendanceMath
import com.jiitsphere.app.core.AttendanceRow
import com.jiitsphere.app.core.Load
import com.jiitsphere.app.core.value
import com.jiitsphere.app.ui.Card
import com.jiitsphere.app.ui.EmptyState
import com.jiitsphere.app.ui.LabeledRow
import com.jiitsphere.app.ui.LoadView
import com.jiitsphere.app.ui.Negative
import com.jiitsphere.app.ui.Pill
import com.jiitsphere.app.ui.Positive
import com.jiitsphere.app.ui.ScreenList
import com.jiitsphere.app.ui.trimmed

@Composable
fun SemesterPicker(store: PortalStore) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.testTag("semester-picker").background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Text(store.selectedSemester?.title ?: "Semester", fontWeight = FontWeight.Medium)
        Icon(Icons.Outlined.UnfoldMore, null, Modifier.padding(0.dp))
        DropdownMenu(open, { open = false }) {
            store.semesters.forEach { sem ->
                DropdownMenuItem({ Text(sem.title) }, { open = false; store.launch { selectSemester(sem) } })
            }
        }
    }
}

@Composable
fun AttendanceScreen(store: PortalStore, onOpen: (AttendanceRow) -> Unit) {
    LaunchedEffect(store.selectedSemester) { store.loadAttendance() }
    LoadView(store.attendance, { store.loadAttendance(refresh = true) }) { rows ->
        ScreenList({ store.loadAttendance(refresh = true) }) {
            item {
                var open by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    SemesterPicker(store)
                    Row(Modifier.testTag("target-menu").clickable { open = true }) {
                        Pill("Target ${store.target}%", MaterialTheme.colorScheme.primary)
                        DropdownMenu(open, { open = false }) {
                            AttendanceMath.targets.forEach { t -> DropdownMenuItem({ Text("$t%") }, { store.chooseTarget(t); open = false }) }
                        }
                    }
                }
            }
            if (rows.isEmpty()) item { EmptyState(Icons.Outlined.CheckCircle, "No attendance yet", "Nothing is recorded for this semester.") }
            items(rows, key = { it.id }) { row ->
                AttendanceCard(row, store.counts[row.code], store.target, Modifier.clickable { onOpen(row) })
            }
        }
    }
}

@Composable
private fun AttendanceCard(row: AttendanceRow, counts: Pair<Int, Int>?, target: Int, modifier: Modifier) {
    val resolved = if (row.total == null && counts != null) row.copy(attended = counts.first, total = counts.second) else row
    val safe = AttendanceMath.isSafe(row.percent, target)
    val tint = if (safe) Positive else Negative
    val guidance = AttendanceMath.guidance(resolved, target)
    Card(modifier) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(row.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${row.percent.trimmed()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = tint)
        }
        LinearProgressIndicator({ (row.percent / 100).coerceIn(0.0, 1.0).toFloat() }, Modifier.fillMaxWidth(), tint, MaterialTheme.colorScheme.surfaceContainerHigh)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val a = resolved.attended
            val t = resolved.total
            if (a != null && t != null) Text("$a of $t classes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) else Text("")
            guidance?.let { Pill(it.label, if (it.isSafe) Positive else Negative) }
        }
    }
}

@Composable
fun DailyAttendanceScreen(store: PortalStore, row: AttendanceRow) {
    var state by remember { mutableStateOf<Load<List<AttendanceDay>>>(Load.Idle) }
    suspend fun load(refresh: Boolean) {
        val sem = store.selectedSemester ?: return
        if (state.value == null) state = Load.Loading
        try {
            state = Load.Loaded(store.service.dailyAttendance(store.token, sem.id, row.code, refresh).sortedByDescending { it.date })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ApiError.SessionExpired) store.auth.signOut()
            if (state.value == null) state = Load.Failed(e.message ?: "Something went wrong.")
        }
    }
    LaunchedEffect(row.code) { load(false) }
    LoadView(state, { load(true) }) { days ->
        ScreenList({ load(true) }) {
            item { Text(row.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            if (days.isEmpty()) {
                item { EmptyState(Icons.Outlined.CalendarMonth, "No classes recorded") }
            } else {
                item {
                    Card {
                        Text("By month", fontWeight = FontWeight.SemiBold)
                        AttendanceMath.monthSummary(days).forEach { LabeledRow(it.key, "${it.present} of ${it.total} present") }
                    }
                }
                item { Text("Classes", fontWeight = FontWeight.SemiBold) }
                items(days) { d ->
                    Card {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(d.date, fontWeight = FontWeight.Medium)
                                if (d.topic.isNotEmpty()) Text(d.topic, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Pill(if (d.present) "Present" else "Absent", if (d.present) Positive else Negative)
                        }
                    }
                }
            }
        }
    }
}
