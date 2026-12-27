package com.jiitsphere.app.core

import java.util.UUID

data class Material(
    val id: String,
    val title: String,
    val branch: String,
    val year: Int?,
    val semester: Int?,
    val subject: String,
    val resourceType: String,
    val fileType: String,
    val fileSizeBytes: Double?,
    val fileUrl: String?,
) {
    val sizeLabel: String?
        get() = fileSizeBytes?.takeIf { it > 0 }?.let(::formatBytes)

    companion object {
        fun from(j: J) = Material(
            id = j["_id"].str ?: UUID.randomUUID().toString(),
            title = j["title"].str ?: "Untitled",
            branch = j["branch"].str.orEmpty(),
            year = j["year"].int,
            semester = j["semester"].int,
            subject = j["subject"].str.orEmpty(),
            resourceType = j["resourceType"].str.orEmpty(),
            fileType = j["fileType"].str.orEmpty().lowercase(),
            fileSizeBytes = j["fileSizeBytes"].dbl,
            fileUrl = j["fileUrl"].str?.takeIf { it.isNotBlank() },
        )
    }
}

fun formatBytes(bytes: Double): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000)
    else -> "${bytes.toInt()} B"
}

data class MaterialPage(val items: List<Material>, val page: Int, val totalPages: Int, val total: Int) {
    companion object {
        fun from(data: J, pagination: J): MaterialPage {
            val items = data.arr.map(Material::from)
            return MaterialPage(
                items = items,
                page = pagination["page"].int ?: 1,
                totalPages = pagination["totalPages"].int ?: 1,
                total = pagination["total"].int ?: items.size,
            )
        }
    }
}

data class BrowseOptions(
    val branches: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
    val semesters: List<Int> = emptyList(),
    val subjects: List<String> = emptyList(),
    val resourceTypes: List<String> = emptyList(),
    val resourceTypeCounts: Map<String, Int> = emptyMap(),
) {
    companion object {
        fun from(j: J) = BrowseOptions(
            branches = j["branches"].arr.mapNotNull { it.str },
            years = j["years"].arr.mapNotNull { it.int },
            semesters = j["semesters"].arr.mapNotNull { it.int },
            subjects = j["subjects"].arr.mapNotNull { it.str },
            resourceTypes = j["resourceTypes"].arr.mapNotNull { it.str },
            resourceTypeCounts = j["resourceTypeCounts"].obj.mapNotNull { (k, v) -> v.int?.let { k to it } }.toMap(),
        )
    }
}

data class AuthUser(val userId: String, val name: String, val isDemo: Boolean) {
    companion object {
        fun from(j: J) = AuthUser(j["userId"].str.orEmpty(), j["name"].str ?: "Student", j["demo"].bool ?: false)
    }
}

data class AuthResult(val token: String, val user: AuthUser, val relaySessionId: String?) {
    companion object {
        fun from(j: J): AuthResult? {
            val token = j["token"].str?.takeIf { it.isNotEmpty() } ?: return null
            return AuthResult(token, AuthUser.from(j["user"]), j["relaySessionId"].str)
        }
    }
}

data class Semester(val id: String, val code: String, val number: Int?) {
    val title: String get() = number?.let { "Semester $it" } ?: code.ifEmpty { id }

    companion object {
        fun from(j: J) = Semester(
            id = j["registration_id"].str.orEmpty(),
            code = j["registration_code"].str ?: j["registration_id"].str.orEmpty(),
            number = j["stynumber"].int,
        )
    }
}

fun List<Semester>.newestFirst(): List<Semester> = sortedByDescending { it.number ?: 0 }

data class PortalSession(val mode: String, val realData: Boolean, val semesters: List<Semester>) {
    companion object {
        fun from(j: J) = PortalSession(
            mode = j["mode"].str.orEmpty(),
            realData = j["realData"].bool ?: false,
            semesters = j["semesters"].arr.map(Semester::from).filter { it.id.isNotEmpty() }.newestFirst(),
        )
    }
}

data class AttendanceRow(
    val code: String,
    val name: String,
    val percent: Double,
    val attended: Int?,
    val total: Int?,
    val canMiss: Int,
    val needAttend: Int,
) {
    val id: String get() = code.ifEmpty { name }

    companion object {
        fun from(j: J): AttendanceRow {
            val code = j["subjectcode"].str.orEmpty()
            return AttendanceRow(
                code = code,
                name = j["subjectdesc"].str ?: code,
                percent = j["LTpercantage"].dbl ?: 0.0,
                attended = j["attendedclasses"].int,
                total = j["totalclasses"].int,
                canMiss = j["canmissclasses"].int ?: 0,
                needAttend = j["needattendclasses"].int ?: 0,
            )
        }
    }
}

data class AttendanceDay(val date: String, val present: Boolean, val topic: String) {
    companion object {
        fun from(j: J) = AttendanceDay(
            date = j["datetime"].str.orEmpty(),
            present = j["present"].str.orEmpty().equals("Present", ignoreCase = true),
            topic = j["topic"].str.orEmpty(),
        )
    }
}

data class Profile(val fields: Map<String, String>) {
    val name: String get() = fields["studentname"] ?: "Student"
    val photoSource: String? get() = fields["studentphoto"]

    companion object {
        fun from(j: J) = Profile(j.obj.mapNotNull { (k, v) -> v.str?.takeIf { it.isNotEmpty() }?.let { k to it } }.toMap())
    }
}

data class GradeSummary(val id: String, val sgpa: Double?, val cgpa: Double?, val credits: Double?) {
    companion object {
        fun from(j: J) = GradeSummary(j["registration_id"].str.orEmpty(), j["sgpa"].dbl, j["cgpa"].dbl, j["credits"].dbl)
    }
}

data class GradeRow(val id: String, val code: String, val name: String, val credit: Double?, val grade: String) {
    companion object {
        fun from(j: J): GradeRow {
            val code = j["subjectcode"].str.orEmpty()
            return GradeRow(j["subjectid"].str ?: code, code, j["subjectdesc"].str ?: code, j["credit"].dbl, j["grade"].str ?: "-")
        }
    }
}

data class Grades(val semesters: List<Semester>, val summaries: List<GradeSummary>, val cards: Map<String, List<GradeRow>>) {
    companion object {
        fun from(j: J) = Grades(
            semesters = j["semesters"].arr.map(Semester::from).newestFirst(),
            summaries = j["summaries"].arr.map(GradeSummary::from),
            cards = j["gradeCards"].obj.mapValues { (_, v) -> v.arr.map(GradeRow::from) },
        )
    }
}

data class MarkPart(val name: String, val obtained: Double?, val total: Double?)

data class MarksCourse(val id: String, val name: String, val obtained: Double?, val full: Double?, val parts: List<MarkPart>)

data class MarksData(val courses: List<MarksCourse>) {
    companion object {
        fun from(j: J): MarksData {
            val order = j["exams"].arr.mapNotNull { it.str }
            return MarksData(j["courses"].arr.map { c ->
                val map = c["exams"].obj
                val names = order.ifEmpty { map.keys.sorted() }
                MarksCourse(
                    id = c["code"].str ?: UUID.randomUUID().toString(),
                    name = c["name"].str.orEmpty(),
                    obtained = c["totalObtained"].dbl,
                    full = c["totalFull"].dbl,
                    parts = names.mapNotNull { n ->
                        map[n]?.let { MarkPart(n, it["obtainedWeightage"].dbl, it["totalWeightage"].dbl) }
                    },
                )
            })
        }
    }
}

data class Exam(val subject: String, val date: String, val slot: String, val time: String, val room: String, val seat: String) {
    val timestamp: Long? get() = ExamDate.parse(date)

    companion object {
        fun from(j: J) = Exam(
            subject = j["subject"].str.orEmpty(),
            date = j["date"].str.orEmpty(),
            slot = j["slot"].str.orEmpty(),
            time = j["time"].str.orEmpty(),
            room = j["room"].str.orEmpty(),
            seat = j["seat_number"].str.orEmpty(),
        )
    }
}

data class SubjectDetail(val id: String, val code: String, val name: String, val credits: Double?, val component: String, val faculty: String) {
    companion object {
        fun from(j: J): SubjectDetail {
            val code = j["subjectcode"].str.orEmpty()
            return SubjectDetail(
                id = j["subjectid"].str ?: code,
                code = code,
                name = j["subjectdesc"].str ?: code,
                credits = j["credits"].dbl,
                component = j["component"].str.orEmpty(),
                faculty = j["faculty"].str.orEmpty(),
            )
        }
    }
}

data class SubjectsInfo(val details: List<SubjectDetail>) {
    companion object {
        fun from(j: J) = SubjectsInfo(j["details"].arr.map(SubjectDetail::from))
    }
}

data class Fee(
    val id: String,
    val label: String,
    val totalDemand: Double,
    val paid: Double,
    val due: Double,
    val fine: Double,
    val paymentDate: String,
    val rawStatus: String,
) {
    val status: FeeStatus get() = FeeStatus.derive(totalDemand, paid, due, rawStatus)

    companion object {
        fun from(j: J): Fee {
            val code = j["registration_code"].str.orEmpty()
            return Fee(
                id = j["registration_id"].str ?: UUID.randomUUID().toString(),
                label = j["semester_label"].str ?: code,
                totalDemand = j["total_demand"].dbl ?: 0.0,
                paid = j["paid_amount"].dbl ?: 0.0,
                due = j["due_amount"].dbl ?: 0.0,
                fine = j["fine_amount"].dbl ?: 0.0,
                paymentDate = j["payment_date"].str.orEmpty(),
                rawStatus = j["status"].str.orEmpty(),
            )
        }
    }
}
