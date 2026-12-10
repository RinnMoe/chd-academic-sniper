package com.chd.academicsniper.core

/** 不持有凭证；只读数据及校方归档以宿主返回为准。 */
class RegistrationService(private val api: ActivityApi, private val cache: ActivityCacheStore) {
    suspend fun myTickets(): List<Registration> {
        val activities = cache.load()?.activities.orEmpty().associateBy { it.id }
        return api.queryMyRegistrations().map { row ->
            row.copy(activity = activities[row.academicId] ?: row.activity)
        }
    }
    suspend fun ticketStatus(registrationId: String, academicId: String? = null): TicketStatus {
        require(registrationId.isNotBlank())
        val detail = api.queryRegistrationDetail(registrationId)?.also {
            require(it.id == registrationId) { "Registration detail identity mismatch" }
            require(academicId == null || it.academicId == academicId) { "Activity identity mismatch" }
        }
        val id = detail?.academicId ?: academicId
        return TicketStatus(detail, id?.let { api.getActivityDetail(it)?.inspectRaw?.let { raw ->
            when (raw) { "是" -> true; "否" -> false; else -> null }
        } })
    }
    suspend fun myAttendance(): AttendanceArchive = api.queryPersonalRecords()

    /** 自主登记绝不计入官方学分。未归类记录保留在 Other。 */
    fun creditSummary(archive: AttendanceArchive): Classification.CreditBuckets<AttendanceRecord> =
        Classification.bucketByCredit(
            archive.records.filterNot { it.isCustom }.distinctBy { it.id },
            { Classification.creditOf(it.academicName, it.academicType, it.academicCode).key },
            archive.typeCounts.map { it.type to it.count }
        )
}
