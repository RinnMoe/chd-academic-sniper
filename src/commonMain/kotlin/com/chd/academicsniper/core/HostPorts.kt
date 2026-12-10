package com.chd.academicsniper.core

/** 账号作用域、生命周期、原子写入与异常传播由宿主保证。 */
interface ActivityCacheStore {
    suspend fun load(): ActivityCacheSnapshot?
    suspend fun save(snapshot: ActivityCacheSnapshot)
    suspend fun clear()
}
interface CustomAttendanceStore {
    suspend fun load(): List<AttendanceRecord>
    /** 只接受 isCustom=true 的记录；宿主提供原子更新。 */
    suspend fun replace(records: List<AttendanceRecord>)
}
interface ActivityPreferences {
    suspend fun load(): ActivitySettings
    suspend fun save(settings: ActivitySettings)
}
data class ActivitySettings(
    val cacheTtlMinutes: Int = 120,
    val newActivityNotificationsEnabled: Boolean = false
) {
    init { require(cacheTtlMinutes > 0) }
}
interface ActivityNotifier {
    suspend fun notifyNewActivities(activities: List<Activity>)
    suspend fun scheduleRegistrationReminder(activityId: String, atEpochMillis: Long)
    suspend fun cancelRegistrationReminder(activityId: String)
}
fun interface ActivityClock { fun nowMillis(): Long }

/** 宿主创建和销毁；无独立 Application、全局单例或后台 scope。 */
class AppContainer(
    val api: ActivityApi,
    val identity: AcademicIdentityProvider,
    val cacheStore: ActivityCacheStore,
    val customAttendanceStore: CustomAttendanceStore,
    val preferences: ActivityPreferences,
    val notifier: ActivityNotifier,
    val clock: ActivityClock
) {
    val registration = RegistrationService(api, cacheStore)
}
