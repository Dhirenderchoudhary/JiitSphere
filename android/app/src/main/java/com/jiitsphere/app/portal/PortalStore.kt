package com.jiitsphere.app.portal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiitsphere.app.core.ApiError
import com.jiitsphere.app.core.AttendanceRow
import com.jiitsphere.app.core.AuthState
import com.jiitsphere.app.core.Exam
import com.jiitsphere.app.core.Fee
import com.jiitsphere.app.core.Grades
import com.jiitsphere.app.core.JiitService
import com.jiitsphere.app.core.Load
import com.jiitsphere.app.core.Profile
import com.jiitsphere.app.core.Semester
import com.jiitsphere.app.core.SubjectsInfo
import com.jiitsphere.app.core.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class PortalStore(val auth: AuthState, val service: JiitService) : ViewModel() {
    var semesters by mutableStateOf<List<Semester>>(emptyList())
    var selectedSemester by mutableStateOf<Semester?>(null)
    var target by mutableStateOf(auth.readTarget())
    var attendance by mutableStateOf<Load<List<AttendanceRow>>>(Load.Idle)
    var counts by mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap())
    var grades by mutableStateOf<Load<Grades>>(Load.Idle)
    var exams by mutableStateOf<Load<List<Exam>>>(Load.Idle)
    var subjects by mutableStateOf<Load<SubjectsInfo>>(Load.Idle)
    var fees by mutableStateOf<Load<List<Fee>>>(Load.Idle)
    var profile by mutableStateOf<Load<Profile>>(Load.Idle)
    var photo by mutableStateOf<ByteArray?>(null)
    var sessionReady by mutableStateOf<Load<Boolean>>(Load.Idle)
    var refreshing by mutableStateOf(false)

    val token: String get() = auth.login.value?.token.orEmpty()

    fun chooseTarget(v: Int) {
        target = v
        auth.writeTarget(v)
    }

    /** An ended session signs the student out, anything else becomes a message. */
    private suspend fun <T> run(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is ApiError.SessionExpired) auth.signOut()
        Result.failure(e)
    }

    private fun msg(e: Throwable) = e.message ?: "Something went wrong."

    fun launch(block: suspend PortalStore.() -> Unit) {
        viewModelScope.launch { block() }
    }

    suspend fun bootstrap() {
        val login = auth.login.value ?: return
        if (sessionReady is Load.Loaded) return
        sessionReady = Load.Loading
        if (login.isDemo) run { service.sdkLogin(login.token, login.userId) }
        run { service.session(token) }.fold({ s ->
            semesters = s.semesters
            if (selectedSemester == null || s.semesters.none { it.id == selectedSemester?.id }) {
                selectedSemester = s.semesters.firstOrNull()
            }
            sessionReady = Load.Loaded(true)
        }, { sessionReady = Load.Failed(msg(it)) })
    }

    suspend fun loadAttendance(refresh: Boolean = false) {
        val sem = selectedSemester ?: return
        if (!refresh && attendance is Load.Loaded) return
        if (attendance.value == null) attendance = Load.Loading
        run { service.attendance(token, sem.id, refresh) }.fold({ rows ->
            attendance = Load.Loaded(rows)
            if (rows.any { it.total == null }) {
                run { service.attendanceCounts(token, sem.id) }.getOrNull()?.let { counts = it }
            }
        }, { if (attendance.value == null) attendance = Load.Failed(msg(it)) })
    }

    suspend fun selectSemester(sem: Semester) {
        selectedSemester = sem
        attendance = Load.Idle
        counts = emptyMap()
        subjects = Load.Idle
        loadAttendance()
    }

    suspend fun loadGrades(refresh: Boolean = false) = fill({ grades }, { grades = it }, refresh) { service.grades(token, refresh) }
    suspend fun loadExams(refresh: Boolean = false) = fill({ exams }, { exams = it }, refresh) { service.exams(token, refresh) }
    suspend fun loadFees(refresh: Boolean = false) = fill({ fees }, { fees = it }, refresh) { service.fees(token, refresh) }

    suspend fun loadSubjects(refresh: Boolean = false) {
        val sem = selectedSemester ?: return
        fill({ subjects }, { subjects = it }, refresh) { service.subjects(token, sem.id, refresh) }
    }

    suspend fun loadProfile(refresh: Boolean = false) {
        fill({ profile }, { profile = it }, refresh) { service.profile(token, refresh) }
        val source = profile.value?.photoSource
        if (photo == null && source != null) photo = run { service.profilePhoto(token, source) }.getOrNull()
    }

    private suspend fun <T> fill(get: () -> Load<T>, set: (Load<T>) -> Unit, refresh: Boolean, fetch: suspend () -> T) {
        if (!refresh && get() is Load.Loaded) return
        if (get().value == null) set(Load.Loading)
        run(fetch).fold({ set(Load.Loaded(it)) }, { if (get().value == null) set(Load.Failed(msg(it))) })
    }

    fun resetAll() {
        semesters = emptyList(); selectedSemester = null
        attendance = Load.Idle; counts = emptyMap(); grades = Load.Idle; exams = Load.Idle
        subjects = Load.Idle; fees = Load.Idle; profile = Load.Idle; photo = null; sessionReady = Load.Idle
    }
}
