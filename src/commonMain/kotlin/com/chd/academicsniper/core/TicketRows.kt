package com.chd.academicsniper.core

/** 校方详情优先，缺字段不伪造。状态位不推断官方出勤。 */
object TicketRows {
    data class Row(val label: String, val value: String)
    fun of(row: Registration, detail: RegistrationDetail?, inspect: Boolean?): List<Row> {
        require(detail == null || (detail.id == row.id && detail.academicId == row.academicId))
        return listOf(
            Row("报名记录 ID", detail?.id ?: row.id),
            Row("活动 ID", detail?.academicId ?: row.academicId),
            Row("学生姓名", detail?.studentName.orEmpty()),
            Row("学号", detail?.studentNo.orEmpty()),
            Row("所属学院", detail?.college.orEmpty()),
            Row("所在年级", detail?.grade.orEmpty()),
            Row("报名提交时间", (detail?.registrationTime ?: row.registrationTime).orEmpty()),
            Row("报名状态位 (useState)", (detail?.useState ?: row.useState)?.takeIf { it.isNotBlank() } ?: "未记录"),
            Row("现场检票要求", when(inspect) { true -> "需要现场检票核销"; false -> "免检票"; null -> "以主办方要求为准" })
        ).filter { it.value.isNotBlank() }
    }
}
