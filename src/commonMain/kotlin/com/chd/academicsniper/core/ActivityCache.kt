package com.chd.academicsniper.core

data class ActivityCacheSnapshot(
    val activities: List<Activity>,
    val savedAt: Long,
    val total: Int?,
    val partial: Boolean
) {
    fun isFresh(now: Long, ttlMillis: Long): Boolean =
        !partial && now >= savedAt && ttlMillis > 0 && now - savedAt < ttlMillis
}

/** 纯快照转换。宿主串行提交、校验账号/会话及缓存世代；完整分页成功后才替换完整快照。 */
object ActivityCache {
    fun mergeFirstPage(previous: ActivityCacheSnapshot?, page: ActivityPage, now: Long): ActivityCacheSnapshot {
        val old = previous?.activities.orEmpty().associateBy { it.id }
        val fresh = page.rows.map { mergeRow(old[it.id], it) }.distinctBy { it.id }
        val ids = fresh.map { it.id }.toSet()
        return ActivityCacheSnapshot(fresh + previous?.activities.orEmpty().filterNot { it.id in ids },
            now, page.total, true)
    }

    fun replaceComplete(previous: ActivityCacheSnapshot?, pages: List<ActivityPage>, now: Long): ActivityCacheSnapshot {
        require(pages.isNotEmpty())
        val old = previous?.activities.orEmpty().associateBy { it.id }
        val rows = pages.flatMap { it.rows }.distinctBy { it.id }
        val total = pages.last().total
        require(pages.last().hasMore != true && (if (total != null) rows.size >= total else pages.last().hasMore == false)) { "Incomplete full sync" }
        return ActivityCacheSnapshot(rows.map { mergeRow(old[it.id], it) }, now, total, false)
    }

    /** 真实探测才有有效时间戳，过期/缺失/时钟回退均需重新查询。 */
    fun needsVotesProbe(activity: Activity, now: Long, ttlMillis: Long): Boolean {
        require(ttlMillis > 0)
        val fetchedAt = activity.votesFetchedAt ?: return true
        return activity.remainingVotes?.let { it < 0 } != false ||
            fetchedAt < 0 || now < fetchedAt || now - fetchedAt >= ttlMillis
    }

    /** 仅新鲜探测可用于当前余票状态，原始快照仍保留用于展示历史数值。 */
    fun freshVotes(activity: Activity, now: Long, ttlMillis: Long = DEFAULT_VOTES_TTL_MILLIS): Int? =
        if (needsVotesProbe(activity, now, ttlMillis)) null else activity.remainingVotes

    /** 按可见页选取需探测的活动；去重，过滤未知 ID 和已结束/已截止活动。
     * 实际请求、限流、取消、并发去重由宿主负责。
     */
    fun votesProbeTargets(snapshot: ActivityCacheSnapshot, visibleIds: List<String>, now: Long, ttlMillis: Long): List<String> {
        require(ttlMillis > 0)
        val byId = snapshot.activities.associateBy { it.id }
        return visibleIds.distinct().mapNotNull { id ->
            byId[id]?.takeIf { !it.isFinished(now) && !it.isGrabEnded(now) &&
                needsVotesProbe(it, now, ttlMillis) }?.id
        }
    }

    /** 仅接受详情接口实际返回的非负余票，失败/缺值不覆盖旧探测。
     * fetchedAt 为宿主记录的探测时间（请求开始时间，便于拒绝迟到旧响应）。
     * 不延长列表 TTL；失效/清空后的旧请求必须由宿主缓存世代屏障拒绝。
     */
    fun updateDetail(snapshot: ActivityCacheSnapshot, detail: Activity, fetchedAt: Long): ActivityCacheSnapshot {
        require(fetchedAt >= 0)
        val measured = (detail.remainingVotes ?: detail.votes)?.takeIf { it >= 0 } ?: return snapshot
        return snapshot.copy(activities = snapshot.activities.map { row ->
            if (row.id != detail.id || row.votesFetchedAt?.let { it > fetchedAt } == true) row
            else row.copy(
                remainingVotes = measured,
                votesFetchedAt = fetchedAt,
                totalVotes = maxOf(row.totalVotes ?: 0, row.votes ?: 0, detail.totalVotes ?: 0).takeIf { it > 0 },
                ybm = detail.ybm ?: row.ybm
            )
        })
    }

    /** 报名/退选成功后清空旧余票；调用方还须取消在途探测并禁止迟到响应回写。 */
    fun invalidateVotes(snapshot: ActivityCacheSnapshot, activityId: String): ActivityCacheSnapshot =
        snapshot.copy(activities = snapshot.activities.map {
            if (it.id == activityId) it.copy(remainingVotes = null, votesFetchedAt = null) else it
        })

    /** 列表配额不代表余票；只有带有效时间戳的真实探测能替换旧探测。 */
    private fun mergeRow(old: Activity?, fresh: Activity): Activity {
        val freshAt = fresh.votesFetchedAt
        val oldAt = old?.votesFetchedAt
        val freshValid = fresh.remainingVotes?.let { it >= 0 } == true && freshAt != null && freshAt >= 0
        val oldValid = old?.remainingVotes?.let { it >= 0 } == true && oldAt != null && oldAt >= 0
        val source = when {
            freshValid && (!oldValid || freshAt!! >= oldAt!!) -> fresh
            oldValid -> old
            else -> null
        }
        return fresh.copy(
            totalVotes = maxOf(old?.totalVotes ?: 0, old?.votes ?: 0,
                fresh.totalVotes ?: 0, fresh.votes ?: 0).takeIf { it > 0 },
            remainingVotes = source?.remainingVotes,
            votesFetchedAt = source?.votesFetchedAt
        )
    }
}
