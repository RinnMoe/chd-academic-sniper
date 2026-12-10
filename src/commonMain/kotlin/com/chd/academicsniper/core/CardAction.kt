package com.chd.academicsniper.core

enum class CardAction { Finished, GrabEnded, Ongoing, Reminder, Register, SoldOut, None }
object CardActions {
    fun of(activity: Activity, now: Long, ttlMillis: Long = DEFAULT_VOTES_TTL_MILLIS): CardAction = when {
        activity.isFinished(now) -> CardAction.Finished
        activity.isGrabEnded(now) -> CardAction.GrabEnded
        activity.startMs?.let { now >= it } == true -> CardAction.Ongoing
        activity.isGrabNotStarted(now) -> CardAction.Reminder
        activity.isGrabWindowOpen(now) && ActivityCache.freshVotes(activity, now, ttlMillis) == 0 -> CardAction.SoldOut
        GrabGate.allowsRegistration(activity, now, ttlMillis) -> CardAction.Register
        else -> CardAction.None
    }
    fun isEnabled(action: CardAction): Boolean = action == CardAction.Reminder || action == CardAction.Register
}
