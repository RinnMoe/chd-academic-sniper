package com.chd.academicsniper.core

/** 无测试放行开关；未知报名窗口由宿主校验，不自行提交。 */
object GrabGate {
    fun allowsRegistration(activity: Activity?, now: Long, ttlMillis: Long = DEFAULT_VOTES_TTL_MILLIS): Boolean =
        activity != null && !activity.isFinished(now) &&
            (activity.startMs?.let { now < it } ?: true) &&
            activity.ticketStartMs != null && activity.ticketEndMs != null &&
            activity.isGrabWindowOpen(now) && ActivityCache.freshVotes(activity, now, ttlMillis) != 0
}
