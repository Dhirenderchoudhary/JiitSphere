package com.jiitsphere.app.portal

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.jiitsphere.app.core.ApiError
import com.jiitsphere.app.core.ExamDate
import com.jiitsphere.app.core.FeeStatus
import com.jiitsphere.app.core.Load
import com.jiitsphere.app.core.MarksData
import com.jiitsphere.app.core.Money
import com.jiitsphere.app.core.Semester
import com.jiitsphere.app.core.value
import com.jiitsphere.app.ui.Caution
import com.jiitsphere.app.ui.Card
import com.jiitsphere.app.ui.EmptyState
import com.jiitsphere.app.ui.LabeledRow
import com.jiitsphere.app.ui.LoadView
import com.jiitsphere.app.ui.Negative
import com.jiitsphere.app.ui.Pill
import com.jiitsphere.app.ui.Positive
import com.jiitsphere.app.ui.ScreenList
import com.jiitsphere.app.ui.trimmed
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@Composable
fun GradesScreen(store: PortalStore, onMarks: (Semester) -> Unit) {
    LaunchedEffect(Unit) { store.loadGrades() }
    var selected by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(false) }
    LoadView(store.grades, { store.loadGrades(refresh = true) }) { grades ->
        val sems = grades.semesters
        val current = selected ?: sems.firstOrNull()?.id
        ScreenList({ store.loadGrades(refresh = true) }) {
            grades.summaries.firstOrNull { it.id == sems.firstOrNull()?.id }?.let { latest ->
                item {
                    Card {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                            Stat("CGPA", latest.cgpa?.trimmed() ?: "-")
                            Stat("Current SGPA", latest.sgpa?.trimmed() ?: "-")
                        }
                    }
                }
            }
            if (sems.isEmpty()) {
                item { EmptyState(Icons.Outlined.BarChart, "No grades yet") }
                return@ScreenList
            }
            item {
                Card {
                    Box {
                        Row(Modifier.testTag("grade-semester").clickable { open = true }.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("Semester", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(sems.firstOrNull { it.id == current }?.title ?: "", fontWeight = FontWeight.Medium)
                        }
                        DropdownMenu(open, { open = false }) {
                            sems.forEach { s -> DropdownMenuItem({ Text(s.title) }, { selected = s.id; open = false }) }
                        }
                    }
                    grades.summaries.firstOrNull { it.id == current }?.let { sum ->
                        LabeledRow("SGPA", sum.sgpa?.trimmed() ?: "-")
                        LabeledRow("CGPA", sum.cgpa?.trimmed() ?: "-")
                        LabeledRow("Credits", sum.credits?.trimmed() ?: "-")
                    }
                }
            }
            item { Text("Subjects", fontWeight = FontWeight.SemiBold) }
            items(grades.cards[current ?: ""].orEmpty(), key = { it.id + it.code }) { row ->
                Card {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(row.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${row.code}  ${row.credit?.let { "${it.trimmed()} credits" }.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(row.grade, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            sems.firstOrNull { it.id == current }?.let { sem ->
                item {
                    OutlinedButton({ onMarks(sem) }, Modifier.fillMaxWidth().testTag("marks-link")) { Text("Marks and PDF") }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MarksScreen(store: PortalStore, semester: Semester) {
    var state by remember { mutableStateOf<Load<MarksData>>(Load.Idle) }
    var pdf by remember { mutableStateOf<File?>(null) }
    var pdfError by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun load(refresh: Boolean) {
        if (state.value == null) state = Load.Loading
        try {
            state = Load.Loaded(store.service.marksData(store.token, semester, refresh))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ApiError.SessionExpired) store.auth.signOut()
            if (state.value == null) state = Load.Failed(e.message ?: "Something went wrong.")
        }
    }

    fun download() {
        scope.launch {
            downloading = true
            pdfError = null
            try {
                val bytes = store.service.marksPdf(store.token, semester)
                val file = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, "Marks-${semester.code}.pdf") }
                file.writeBytes(bytes)
                pdf = file
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                pdfError = if (store.auth.login.value?.isDemo == true) "The marks PDF is not available in demo mode." else e.message
            } finally {
                downloading = false
            }
        }
    }

    LaunchedEffect(semester.id) { load(false) }
    LoadView(state, { load(true) }) { data ->
        ScreenList({ load(true) }) {
            item { Text(semester.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            if (data.courses.isEmpty()) item { EmptyState(Icons.Outlined.Description, "No marks published") }
            items(data.courses, key = { it.id + it.name }) { c ->
                Card {
                    Text(c.name, fontWeight = FontWeight.SemiBold)
                    c.parts.forEach { LabeledRow(it.name, "${it.obtained?.trimmed() ?: "-"} / ${it.total?.trimmed() ?: "-"}") }
                    LabeledRow("Total", "${c.obtained?.trimmed() ?: "-"} / ${c.full?.trimmed() ?: "-"}", bold = true)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val file = pdf
                    if (file != null) {
                        Button({ sharePdf(context, file) }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Share, null); Text("  Share marks PDF") }
                    } else {
                        OutlinedButton(::download, Modifier.fillMaxWidth().testTag("download-pdf"), !downloading) {
                            if (downloading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Outlined.Download, null)
                            Text("  Download marks PDF")
                        }
                    }
                    pdfError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

fun sharePdf(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

@Composable
fun ExamsScreen(store: PortalStore) {
    LaunchedEffect(Unit) { store.loadExams() }
    LoadView(store.exams, { store.loadExams(refresh = true) }) { exams ->
        val sorted = exams.sortedBy { it.timestamp ?: Long.MAX_VALUE }
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        ScreenList({ store.loadExams(refresh = true) }) {
            if (sorted.isEmpty()) item { EmptyState(Icons.Outlined.CalendarMonth, "No exams scheduled", "Your date sheet will show here once published.") }
            items(sorted) { exam ->
                val past = (exam.timestamp ?: Long.MAX_VALUE) < today
                Card(Modifier.alpha(if (past) 0.55f else 1f)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text(exam.subject, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                        if (past) Pill("Done")
                    }
                    Text(exam.timestamp?.let(ExamDate::label) ?: exam.date)
                    if (exam.time.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(exam.time, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (exam.slot.isNotEmpty()) Pill("Slot ${exam.slot}")
                        if (exam.room.isNotEmpty()) Pill("Room ${exam.room}")
                        if (exam.seat.isNotEmpty()) Pill("Seat ${exam.seat}")
                    }
                }
            }
        }
    }
}

@Composable
fun SubjectsScreen(store: PortalStore) {
    LaunchedEffect(store.selectedSemester) { store.loadSubjects() }
    LoadView(store.subjects, { store.loadSubjects(refresh = true) }) { info ->
        ScreenList({ store.loadSubjects(refresh = true) }) {
            item { Row { SemesterPicker(store) } }
            if (info.details.isEmpty()) item { EmptyState(Icons.Outlined.Book, "No subjects", "No registered subjects for this semester.") }
            items(info.details, key = { it.id + it.code }) { s ->
                Card {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text(s.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.credits?.let { Pill("${it.trimmed()} credits", MaterialTheme.colorScheme.primary) }
                        if (s.component.isNotEmpty()) Pill(s.component)
                    }
                    if (s.faculty.isNotEmpty()) Text(s.faculty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun FeesScreen(store: PortalStore) {
    LaunchedEffect(Unit) { store.loadFees() }
    LoadView(store.fees, { store.loadFees(refresh = true) }) { fees ->
        ScreenList({ store.loadFees(refresh = true) }) {
            if (fees.isEmpty()) item { EmptyState(Icons.Outlined.CurrencyRupee, "No fee records") }
            items(fees, key = { it.id }) { fee ->
                Card {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(fee.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Pill(fee.status.label, when (fee.status) {
                            FeeStatus.Paid -> Positive
                            FeeStatus.Partial -> Caution
                            FeeStatus.Unpaid -> Negative
                            FeeStatus.Unknown -> MaterialTheme.colorScheme.onSurfaceVariant
                        })
                    }
                    LabeledRow("Total demand", Money.inr(fee.totalDemand))
                    LabeledRow("Paid", Money.inr(fee.paid))
                    LabeledRow("Due", Money.inr(fee.due))
                    if (fee.fine > 0) LabeledRow("Fine", Money.inr(fee.fine))
                    if (fee.paymentDate.isNotEmpty()) LabeledRow("Last payment", fee.paymentDate)
                }
            }
        }
    }
}

private val shown = listOf(
    "program" to "Program", "branchdesc" to "Branch", "semester" to "Semester", "sectioncode" to "Section",
    "batch" to "Batch", "academicyear" to "Academic year", "apaarid" to "APAAR ID", "gender" to "Gender",
    "dateofbirth" to "Date of birth", "mobile" to "Mobile", "instituteemail" to "Institute email",
    "personalemail" to "Personal email", "fathername" to "Father", "mothername" to "Mother",
    "bloodgroup" to "Blood group", "category" to "Category", "nationality" to "Nationality",
)

@Composable
fun ProfileScreen(store: PortalStore, onSignOut: () -> Unit) {
    LaunchedEffect(Unit) { store.loadProfile() }
    LoadView(store.profile, { store.loadProfile(refresh = true) }) { profile ->
        ScreenList({ store.loadProfile(refresh = true) }) {
            item {
                Card {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val bitmap = remember(store.photo) { store.photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                        if (bitmap != null) {
                            Image(bitmap.asImageBitmap(), null, Modifier.size(64.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        } else {
                            Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), Alignment.Center) {
                                Text(
                                    profile.name.split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().toString() },
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column {
                            Text(profile.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(profile.fields["enrollmentno"].orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Card {
                    Text("Details", fontWeight = FontWeight.SemiBold)
                    shown.filter { !profile.fields[it.first].isNullOrEmpty() }.forEach { LabeledRow(it.second, profile.fields[it.first].orEmpty()) }
                }
            }
            item {
                OutlinedButton(onSignOut, Modifier.fillMaxWidth().testTag("profile-sign-out")) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
