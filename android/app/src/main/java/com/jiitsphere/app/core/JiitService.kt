package com.jiitsphere.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MaterialFilters(
    val branch: String? = null,
    val year: Int? = null,
    val semester: Int? = null,
    val subject: String? = null,
    val resourceType: String? = null,
    val search: String = "",
) {
    val isEmpty get() = branch == null && year == null && semester == null && subject == null && resourceType == null && search.isEmpty()
    val activeCount get() = listOfNotNull(branch, year, semester, subject, resourceType).size
}

/** Every JiitSphere endpoint the app calls, in one place. */
class JiitService(val api: ApiClient = ApiClient()) {

    suspend fun browse(branch: String?, year: Int?, semester: Int?, subject: String?) = BrowseOptions.from(
        api.json("materials/filters/browse", mapOf(
            "branch" to branch, "year" to year?.toString(), "semester" to semester?.toString(), "subject" to subject,
        ))
    )

    suspend fun materials(f: MaterialFilters, page: Int): MaterialPage {
        val root = api.envelope("materials", mapOf(
            "branch" to f.branch, "year" to f.year?.toString(), "semester" to f.semester?.toString(),
            "subject" to f.subject, "resourceType" to f.resourceType, "search" to f.search.trim(),
            "page" to page.toString(), "limit" to "20",
        ))
        return MaterialPage.from(if (root["data"].isNull) root else root["data"], root["pagination"])
    }

    suspend fun demoLogin(): AuthResult =
        AuthResult.from(api.json("auth/demo-login", method = "POST", body = emptyMap())) ?: throw ApiError.InvalidResponse

    suspend fun redeem(code: String): AuthResult =
        AuthResult.from(api.json("auth/link-code/redeem", method = "POST", body = mapOf("code" to code))) ?: throw ApiError.InvalidResponse

    suspend fun portalGoogle(login: Map<String, Any?>): AuthResult {
        val payload = login + ("tokendate" to browserDateString())
        return AuthResult.from(api.json("auth/portal-google", method = "POST", body = mapOf("response" to payload)))
            ?: throw ApiError.InvalidResponse
    }

    suspend fun sdkLogin(token: String, userId: String, relaySessionId: String? = null): Boolean {
        val body = buildMap<String, Any?> {
            put("userId", userId)
            if (relaySessionId != null) put("relaySessionId", relaySessionId)
        }
        return api.json("portal/sdk/login", token = token, method = "POST", body = body)["realData"].bool ?: false
    }

    suspend fun me(token: String): J = api.json("auth/me", token = token)

    private suspend fun sdk(path: String, token: String, query: Map<String, String?> = emptyMap(), refresh: Boolean): J =
        api.json("portal/sdk/$path", if (refresh) query + ("refresh" to "1") else query, token)

    suspend fun session(token: String) = PortalSession.from(sdk("session", token, refresh = false))

    suspend fun attendance(token: String, semester: String, refresh: Boolean) =
        sdk("attendance", token, mapOf("semester" to semester), refresh)["studentattendancelist"].arr.map(AttendanceRow::from)

    suspend fun attendanceCounts(token: String, semester: String): Map<String, Pair<Int, Int>> =
        sdk("attendance/counts", token, mapOf("semester" to semester), false)["counts"].obj.mapNotNull { (k, v) ->
            val a = v["attended"].int
            val t = v["total"].int
            if (a != null && t != null && t > 0) k to (a to t) else null
        }.toMap()

    suspend fun dailyAttendance(token: String, semester: String, subject: String, refresh: Boolean) =
        sdk("attendance/subject", token, mapOf("semester" to semester, "subject" to subject), refresh)["studentAttdsummarylist"].arr.map(AttendanceDay::from)

    suspend fun profile(token: String, refresh: Boolean) = Profile.from(sdk("profile", token, refresh = refresh))

    suspend fun profilePhoto(token: String, source: String): ByteArray {
        if (source.startsWith("/")) return api.site(source)
        val (data, type) = api.raw("portal/sdk/profile/photo", mapOf("source" to source), token)
        if (!type.lowercase().startsWith("image/") || data.isEmpty()) throw ApiError.InvalidResponse
        return data
    }

    suspend fun grades(token: String, refresh: Boolean) = Grades.from(sdk("grades", token, refresh = refresh))

    suspend fun marksData(token: String, s: Semester, refresh: Boolean) =
        MarksData.from(sdk("marks/data", token, mapOf("registration_id" to s.id, "registration_code" to s.code), refresh))

    suspend fun marksPdf(token: String, s: Semester): ByteArray {
        val (data, type) = api.raw("portal/sdk/marks/download", mapOf("registration_id" to s.id, "registration_code" to s.code), token)
        if (!type.lowercase().contains("pdf") && String(data.take(5).toByteArray()) != "%PDF-") {
            throw ApiError.Server("The portal returned an invalid PDF.")
        }
        return data
    }

    suspend fun exams(token: String, refresh: Boolean) = sdk("exams", token, refresh = refresh).arr.map(Exam::from)

    suspend fun subjects(token: String, semester: String, refresh: Boolean) =
        SubjectsInfo.from(sdk("subjects", token, mapOf("semester" to semester), refresh))

    suspend fun fees(token: String, refresh: Boolean) = sdk("fees", token, refresh = refresh).arr.map(Fee::from)

    companion object {
        /** Same shape as JavaScript's Date.toString(), which the portal expects when renewing. */
        fun browserDateString(date: Date = Date(), zone: TimeZone = TimeZone.getDefault()): String {
            val main = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT'Z", Locale.ENGLISH).apply { timeZone = zone }
            val name = SimpleDateFormat("zzzz", Locale.ENGLISH).apply { timeZone = zone }
            return "${main.format(date)} (${name.format(date)})"
        }
    }
}
