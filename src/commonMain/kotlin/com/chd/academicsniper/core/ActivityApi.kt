package com.chd.academicsniper.core

/** MyCHU 实现；本模块不拥有会话、HTTP、Token 或任意 URL 请求能力。
 * 所有实例绑定单个账号及会话生命周期；失败不得伪装为空列表。
 * 只读接口失败抛出宿主脱敏异常，取消须向上传播。
 * 写操作仅响应显式用户动作；网络结果不明确时返回 Unknown，不自动重放。
 */
interface ActivityApi {
    suspend fun getActivityList(category: String = "", pageNum: Int = 1, pageSize: Int = 20): ActivityPage
    /** 详情 votes 为校方实时余票（非列表配额）；缺值保留 null。
     * 宿主记录探测请求开始时间，按账号/缓存世代校验后调用 updateDetail。
     */
    suspend fun getActivityDetail(id: String): Activity?
    suspend fun queryMyRegistrations(): List<Registration>
    suspend fun queryRegistrationDetail(registrationId: String): RegistrationDetail?
    suspend fun queryPersonalRecords(): AttendanceArchive
    /** 宿主在用户确认后重新核实报名资格、窗口和当前余票，不以缓存作提交依据。 */
    suspend fun submitRegistration(academicId: String): MutationResult
    suspend fun refundRegistration(registrationId: String): MutationResult
    suspend fun checkInTicket(scannedCode: String, academicId: String?): MutationResult
}

/** 不接收凭证，仅提供已经由宿主认证的业务身份。 */
interface AcademicIdentityProvider {
    suspend fun currentProfile(): UserProfile?
}
sealed interface MutationResult {
    data object Confirmed : MutationResult
    data class Rejected(val reason: String) : MutationResult
    data object Unknown : MutationResult
}
