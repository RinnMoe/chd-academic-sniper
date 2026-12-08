package com.chd.academicsniper.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 个人自主登记出勤记录的本地持久化存储（按账号独立隔离）。
 *
 * 每个学号独立保存在 `custom_attendance_<accountId>.json`，切换账号后互不串号；
 * 首次加载时若检测到旧版全局 `custom_attendance.json`，自动一次性迁移归属到当前登录账号。
 */
class CustomAttendanceStore(private val baseDir: File) {

    constructor(context: Context) : this(context.filesDir)

    companion object {
        private const val LEGACY_FILE_NAME = "custom_attendance.json"

        fun sanitizeAccountKey(accountId: String?): String =
            accountId.orEmpty().trim().replace(Regex("""[^a-zA-Z0-9_-]"""), "_")

        fun fileNameFor(accountId: String?): String {
            val key = sanitizeAccountKey(accountId)
            return if (key.isEmpty()) LEGACY_FILE_NAME else "custom_attendance_$key.json"
        }
    }

    private fun resolveFile(accountId: String?): File? {
        val key = sanitizeAccountKey(accountId)
        if (key.isEmpty()) return null
        val target = File(baseDir, fileNameFor(key))
        val legacy = File(baseDir, LEGACY_FILE_NAME)
        if (!target.exists() && legacy.exists()) {
            runCatching {
                if (!legacy.renameTo(target)) {
                    legacy.copyTo(target, overwrite = true)
                    legacy.delete()
                }
            }
        }
        return target
    }

    @Synchronized
    fun load(accountId: String?): List<RegistrationService.AttendanceRecord> {
        val f = resolveFile(accountId) ?: return emptyList()
        if (!f.exists()) return emptyList()
        return try {
            val text = f.readText()
            val arr = JSONArray(text)
            val list = mutableListOf<RegistrationService.AttendanceRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    RegistrationService.AttendanceRecord(
                        id = obj.optString("id"),
                        academicName = obj.optString("academicName"),
                        academicTheme = obj.optString("academicTheme").takeIf { it.isNotBlank() },
                        academicType = obj.optString("academicType").takeIf { it.isNotBlank() },
                        academicCode = obj.optString("academicCode").takeIf { it.isNotBlank() },
                        startTime = obj.optString("academicStarttime").takeIf { it.isNotBlank() },
                        endTime = obj.optString("academicEndtime").takeIf { it.isNotBlank() },
                        remarks = obj.optString("remarks").takeIf { it.isNotBlank() },
                        isCustom = true,
                        academicOrganizer = obj.optString("academicOrganizer").takeIf { it.isNotBlank() },
                        academicLecturer = obj.optString("academicLecturer").takeIf { it.isNotBlank() },
                        academicAddress = obj.optString("academicAddress").takeIf { it.isNotBlank() }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun save(records: List<RegistrationService.AttendanceRecord>, accountId: String?) {
        val target = resolveFile(accountId) ?: return
        val arr = JSONArray()
        records.forEach { r ->
            val obj = JSONObject().apply {
                put("id", r.id)
                put("academicName", r.academicName)
                put("academicTheme", r.academicTheme.orEmpty())
                put("academicType", r.academicType.orEmpty())
                put("academicCode", r.academicCode.orEmpty())
                put("academicStarttime", r.startTime.orEmpty())
                put("academicEndtime", r.endTime.orEmpty())
                put("remarks", r.remarks.orEmpty())
                put("isCustom", true)
                put("academicOrganizer", r.academicOrganizer.orEmpty())
                put("academicLecturer", r.academicLecturer.orEmpty())
                put("academicAddress", r.academicAddress.orEmpty())
            }
            arr.put(obj)
        }
        try {
            val tmp = File(baseDir, "${target.name}.tmp")
            tmp.writeText(arr.toString(2))
            if (!tmp.renameTo(target)) {
                target.writeText(arr.toString(2))
                tmp.delete()
            }
        } catch (_: Exception) {
            try {
                target.writeText(arr.toString(2))
            } catch (_: Exception) {}
        }
    }

    @Synchronized
    fun add(record: RegistrationService.AttendanceRecord, accountId: String?): List<RegistrationService.AttendanceRecord> {
        val current = load(accountId).toMutableList()
        current.add(0, record.copy(isCustom = true))
        save(current, accountId)
        return current
    }

    @Synchronized
    fun update(record: RegistrationService.AttendanceRecord, accountId: String?): List<RegistrationService.AttendanceRecord> {
        val current = load(accountId).map { if (it.id == record.id) record.copy(isCustom = true) else it }
        save(current, accountId)
        return current
    }

    @Synchronized
    fun delete(id: String, accountId: String?): List<RegistrationService.AttendanceRecord> {
        val current = load(accountId).filter { it.id != id }
        save(current, accountId)
        return current
    }
}
