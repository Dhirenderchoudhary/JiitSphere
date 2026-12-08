package com.jiitsphere.app

import com.jiitsphere.app.core.*
import com.jiitsphere.app.login.LoginCapture
import org.junit.Assert.*
import org.junit.Test
import org.mozilla.javascript.Context
import java.util.Calendar
import java.util.TimeZone

class LogicTest {
    private fun fixtureRoot(name: String): J =
        parseJson(javaClass.getResource("/fixtures/$name.json")!!.readText())

    private fun fixture(name: String): J = fixtureRoot(name).let { if (it["data"].isNull) it else it["data"] }

    @Test fun attendanceCanMiss() = assertEquals(Guidance.CanMiss(20), AttendanceMath.guidance(90, 100, 75))

    @Test fun attendanceNeedAttend() = assertEquals(Guidance.NeedAttend(60), AttendanceMath.guidance(60, 100, 75))

    @Test fun attendanceFullTarget() {
        assertEquals(Guidance.NeedAttend(1), AttendanceMath.guidance(9, 10, 100))
        assertEquals(Guidance.CanMiss(0), AttendanceMath.guidance(10, 10, 100))
        assertNull(AttendanceMath.guidance(0, 0, 75))
    }

    @Test fun guidanceLabels() {
        assertEquals("Can miss 20", Guidance.CanMiss(20).label)
        assertEquals("Need to attend 60", Guidance.NeedAttend(60).label)
    }

    @Test fun monthSummaryGroupsByMonth() {
        val days = listOf(
            AttendanceDay("2025-09-02", true, ""), AttendanceDay("2025-09-03", false, ""), AttendanceDay("2025-10-01", true, ""),
        )
        assertEquals(
            listOf(AttendanceMath.Month("2025-10", 1, 1), AttendanceMath.Month("2025-09", 1, 2)),
            AttendanceMath.monthSummary(days),
        )
    }

    @Test fun feeStatus() {
        assertEquals(FeeStatus.Paid, FeeStatus.derive(100.0, 100.0, 0.0, ""))
        assertEquals(FeeStatus.Partial, FeeStatus.derive(100.0, 40.0, 60.0, ""))
        assertEquals(FeeStatus.Unpaid, FeeStatus.derive(100.0, 0.0, 100.0, ""))
        assertEquals(FeeStatus.Paid, FeeStatus.derive(0.0, 0.0, 0.0, "Cleared"))
        assertEquals(FeeStatus.Unknown, FeeStatus.derive(0.0, 0.0, 0.0, ""))
    }

    @Test fun rupeeFormatting() {
        assertEquals("₹1,12,500", Money.inr(112500.0))
        assertEquals("₹999", Money.inr(999.0))
        assertEquals("₹12,34,567.5", Money.inr(1234567.5))
        assertEquals("₹0", Money.inr(0.0))
    }

    @Test fun examDateFormats() {
        fun parts(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }
        val d = parts(ExamDate.parse("05/12/2025")!!)
        assertEquals(listOf(2025, 11, 5), listOf(d[Calendar.YEAR], d[Calendar.MONTH], d[Calendar.DAY_OF_MONTH]))
        assertEquals(2026, parts(ExamDate.parse("5-1-26")!!)[Calendar.YEAR])
        assertEquals(2, parts(ExamDate.parse("2025-03-09")!!)[Calendar.MONTH])
        assertEquals(1_700_000_000_000L, ExamDate.parse("1700000000"))
        assertNull(ExamDate.parse(""))
        assertNull(ExamDate.parse("TBA"))
    }

    @Test fun linkCode() {
        assertEquals("ABCD2345", LinkCode.normalize("abcd-2345"))
        assertEquals("ABCD2345", LinkCode.normalize("ab0o1icd2345xyz"))
        assertTrue(LinkCode.isComplete("abcd2345"))
        assertFalse(LinkCode.isComplete("abc"))
        assertEquals("ABCD2345", LinkCode.extract("https://jiitsphere.com/link?code=abcd2345"))
    }

    @Test fun sessionExpiryClassification() {
        assertSame(ApiError.SessionExpired, ApiError.classify(401, null))
        assertSame(ApiError.SessionExpired, ApiError.classify(404, "Portal session not found"))
        assertEquals("Material not found", (ApiError.classify(404, "Material not found") as ApiError.Server).message)
        assertNull(ApiError.classify(200, null))
    }

    @Test fun semestersAreNewestFirst() {
        val s = PortalSession.from(fixture("session"))
        assertEquals(5, s.semesters.first().number)
        assertEquals("Semester 5", s.semesters.first().title)
    }

    @Test fun decodesAttendanceFixture() {
        val rows = fixture("att")["studentattendancelist"].arr.map(AttendanceRow::from)
        assertTrue(rows.isNotEmpty())
        assertTrue(rows[0].code.isNotEmpty())
        assertTrue(rows[0].percent > 0)
    }

    @Test fun decodesPortalFixtures() {
        assertTrue(fixture("exams").arr.map(Exam::from).isNotEmpty())
        assertTrue(fixture("fees").arr.map(Fee::from).isNotEmpty())
        assertTrue(Grades.from(fixture("grades")).cards.isNotEmpty())
        assertEquals("Dhirender Choudhary", Profile.from(fixture("profile")).name)
        assertTrue(SubjectsInfo.from(fixture("subjects")).details.isNotEmpty())
        assertTrue(MarksData.from(fixture("marks_data")).courses.isNotEmpty())
    }

    @Test fun decodesMaterialsFixture() {
        val root = fixtureRoot("materials")
        val page = MaterialPage.from(root["data"], root["pagination"])
        assertTrue(page.items.isNotEmpty())
        assertNotNull(page.items[0].fileUrl)
        assertTrue(page.totalPages > 1)
    }

    @Test fun browserDateMatchesJavaScript() {
        val zone = TimeZone.getTimeZone("Asia/Kolkata")
        val text = JiitService.browserDateString(java.util.Date(1_700_000_000_000L), zone)
        assertEquals("Wed Nov 15 2023 03:43:20 GMT+0530 (India Standard Time)", text)
    }

    private fun capture(raw: String): Map<String, Any?>? {
        val cx = Context.enter()
        cx.optimizationLevel = -1
        try {
            val scope = cx.initStandardObjects()
            cx.evaluateString(scope, LoginCapture.EXTRACTOR, "extractor", 1, null)
            scope.put("raw", scope, raw)
            val out = cx.evaluateString(scope, "var r = loginFrom(raw); r ? JSON.stringify(r) : null", "run", 1, null)
            return (out as? CharSequence)?.toString()?.let { LoginCapture.parse(it) }
        } finally {
            Context.exit()
        }
    }

    @Test fun loginCaptureExtractor() {
        assertEquals("v", capture("""{"status":{"responseStatus":"Success"},"response":{"token":"t","value":"v"}}""")?.get("value"))
        assertEquals("JIIT", capture("""{"status":{"responseStatus":"Success"},"response":{"regdata":{"token":"t","institutelist":[{"value":"JIIT","label":"J"}]}}}""")?.get("value"))
        assertNull(capture("""{"status":{"responseStatus":"Failure"},"response":{"token":"t","value":"v"}}"""))
        assertNull(capture("not json"))
    }

    @Test fun loginCaptureAllowlist() {
        assertTrue(LoginCapture.isAllowed("webportal.jiit.ac.in"))
        assertTrue(LoginCapture.isAllowed("accounts.google.com"))
        assertFalse(LoginCapture.isAllowed("evil.com"))
        assertFalse(LoginCapture.isAllowed("webportal.jiit.ac.in.evil.com"))
    }

    @Test fun authStateRoundTrip() {
        val store = MemoryStore()
        val auth = AuthState(store)
        assertNull(auth.login.value)
        auth.signIn("t", "u", true)
        assertEquals(SavedLogin("t", "u", true), AuthState(store).login.value)
        auth.signOut()
        assertNull(AuthState(store).login.value)
    }
}
