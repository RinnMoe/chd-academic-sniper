package com.chd.academicsniper.core

/** 不可变业务快照。时间由宿主按校方时区解析，未知时间保留 null。 */
data class Activity(
    val id: String,
    val name: String,
    val theme: String? = null,
    val code: String? = null,
    val type: String? = null,
    val lecturer: String? = null,
    val organizer: String? = null,
    val introduce: String? = null,
    val photoAddress: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val area: String? = null,
    val campus: String? = null,
    val createdTime: String? = null,
    val inspectRaw: String? = null,
    val ticketStart: String? = null,
    val ticketEnd: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val ticketStartMs: Long? = null,
    val ticketEndMs: Long? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val votes: Int? = null,
    val ybm: Int? = null,
    val remainingVotes: Int? = null,
    val totalVotes: Int? = null,
    /** 最近一次真实详情余票探测时间；配额或失败回退不得写入该字段。 */
    val votesFetchedAt: Long? = null
) {
    init { require(id.isNotBlank()) }
    val needInspect: Boolean get() = inspectRaw == "是"
    fun isFinished(now: Long): Boolean =
        endMs?.let { now >= it } ?: (startMs?.let { now >= it + 4 * 3600_000L } ?: false)
}

data class UserProfile(
    val id: String,
    val name: String,
    val college: String? = null,
    val major: String? = null,
    val grade: String? = null
)

/** id 是报名记录 ID，academicId 是活动 ID，不能混用。 */
data class Registration(
    val id: String,
    val academicId: String,
    val registrationTime: String? = null,
    val useState: String? = null,
    val academicName: String? = null,
    val academicType: String? = null,
    val academicCode: String? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val activity: Activity? = null
) {
    val credit: CreditType get() = activity?.credit
        ?: Classification.creditOf(academicName, academicType, academicCode)
}

data class RegistrationDetail(
    val id: String,
    val academicId: String,
    val registrationTime: String? = null,
    val useState: String? = null,
    val studentName: String? = null,
    val studentNo: String? = null,
    val college: String? = null,
    val grade: String? = null
)

data class AttendanceRecord(
    val id: String,
    val academicName: String,
    val academicTheme: String? = null,
    val academicType: String? = null,
    val academicCode: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val remarks: String? = null,
    val isCustom: Boolean = false,
    val academicOrganizer: String? = null,
    val academicLecturer: String? = null,
    val academicAddress: String? = null
)

data class AttendanceTypeCount(val type: String, val count: Int)
data class AttendanceArchive(
    val records: List<AttendanceRecord>,
    val typeCounts: List<AttendanceTypeCount>,
    val totalAttended: Int? = null
)
data class ActivityPage(val rows: List<Activity>, val total: Int?, val hasMore: Boolean? = null)
data class TicketStatus(val detail: RegistrationDetail?, val needInspect: Boolean?)
