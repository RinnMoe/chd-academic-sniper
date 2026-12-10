package com.chd.academicsniper.core

data class ActivityCacheSnapshot(
    val activities: List<Activity>,
    val savedAt: Long,
    val total: Int?,
    val partial: Boolean
) {
    fun isFresh(now: Long, ttlMillis: Long): Boolean =
        !partial && now >= savedAt && now - savedAt < ttlMillis
}

/** 原 ActivityCache 的分页/历史保留逻辑改成纯快照转换。
 * 由宿主串行协调同步；完整分页成功后才允许替换完整快照。
 */
object ActivityCache {
    fun mergeFirstPage(previous: ActivityCacheSnapshot?, page: ActivityPage, now: Long): ActivityCacheSnapshot {
        val old = previous?.activities.orEmpty().associateBy { it.id }
        val fresh = page.rows.map { preserveCapacity(old[it.id], it) }.distinctBy { it.id }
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
        return ActivityCacheSnapshot(rows.map { preserveCapacity(old[it.id], it) }, now, total, false)
    }

    fun updateDetail(snapshot: ActivityCacheSnapshot, detail: Activity): ActivityCacheSnapshot =
        snapshot.copy(activities = snapshot.activities.map {
            if (it.id != detail.id) it else it.copy(
                remainingVotes = detail.remainingVotes ?: detail.votes,
                totalVotes = maxOf(it.totalVotes ?: 0, it.votes ?: 0, detail.totalVotes ?: 0).takeIf { n -> n > 0 },
                ybm = detail.ybm ?: it.ybm
            )
        })

    private fun preserveCapacity(old: Activity?, fresh: Activity): Activity =
        fresh.copy(totalVotes = maxOf(old?.totalVotes ?: 0, old?.votes ?: 0,
            fresh.totalVotes ?: 0, fresh.votes ?: 0).takeIf { it > 0 })
}
