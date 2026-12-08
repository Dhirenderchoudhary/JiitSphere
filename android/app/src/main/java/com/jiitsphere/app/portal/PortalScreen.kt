package com.jiitsphere.app.portal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jiitsphere.app.App
import com.jiitsphere.app.core.AttendanceRow
import com.jiitsphere.app.core.Load
import com.jiitsphere.app.core.Semester
import com.jiitsphere.app.ui.Caution

enum class PortalSection(val title: String, val icon: ImageVector) {
    Attendance("Attendance", Icons.Outlined.CheckCircle),
    Grades("Grades", Icons.Outlined.BarChart),
    Exams("Exams", Icons.Outlined.CalendarMonth),
    Subjects("Subjects", Icons.Outlined.Book),
    Fees("Fees", Icons.Outlined.CurrencyRupee),
    Profile("Profile", Icons.Outlined.Person),
}

sealed interface Detail {
    data class Daily(val row: AttendanceRow) : Detail
    data class Marks(val semester: Semester) : Detail
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalScreen(app: App, userId: String, modifier: Modifier = Modifier) {
    val store: PortalStore = viewModel(key = "portal-$userId", factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PortalStore(app.auth, app.service) as T
    })
    var section by rememberSaveable { mutableStateOf(PortalSection.Attendance) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    val login by app.auth.login.collectAsState()
    LaunchedEffect(userId) { store.bootstrap() }
    BackHandler(detail != null) { detail = null }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(section.title, fontWeight = FontWeight.SemiBold) },
            navigationIcon = {
                if (login?.isDemo == true) Text("Demo", Modifier.padding(start = 16.dp), Caution, fontWeight = FontWeight.SemiBold, maxLines = 1)
            },
            actions = {
                IconButton({ app.auth.signOut(); store.resetAll() }, Modifier.testTag("sign-out")) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, "Sign out")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        Chips(section) { section = it; detail = null }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f)) {
            when (val s = store.sessionReady) {
                Load.Idle, Load.Loading -> com.jiitsphere.app.ui.LoadView(s, {}) {}
                is Load.Failed -> com.jiitsphere.app.ui.ErrorState(s.message) { store.sessionReady = Load.Idle; store.bootstrap() }
                is Load.Loaded -> when (val d = detail) {
                    is Detail.Daily -> DailyAttendanceScreen(store, d.row)
                    is Detail.Marks -> MarksScreen(store, d.semester)
                    null -> when (section) {
                        PortalSection.Attendance -> AttendanceScreen(store) { detail = Detail.Daily(it) }
                        PortalSection.Grades -> GradesScreen(store) { detail = Detail.Marks(it) }
                        PortalSection.Exams -> ExamsScreen(store)
                        PortalSection.Subjects -> SubjectsScreen(store)
                        PortalSection.Fees -> FeesScreen(store)
                        PortalSection.Profile -> ProfileScreen(store) { app.auth.signOut(); store.resetAll() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chips(selected: PortalSection, onSelect: (PortalSection) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        PortalSection.entries.forEach { s ->
            val on = s == selected
            Row(
                Modifier.testTag("chip-${s.title}")
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .clickable { onSelect(s) }.padding(horizontal = 12.dp, vertical = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                val c = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Icon(s.icon, null, Modifier.padding(0.dp), c)
                Text(s.title, color = c, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}
