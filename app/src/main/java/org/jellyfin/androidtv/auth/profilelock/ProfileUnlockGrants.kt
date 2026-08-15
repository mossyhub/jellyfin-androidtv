package org.jellyfin.androidtv.auth.profilelock

import android.os.SystemClock

data class ProfileUnlockGrant(
	val serverId: String,
	val userId: String,
	val expiresAtMillis: Long,
)

/**
 * Short-lived proof that the local directional lock was completed.
 * Grants live only in memory, are bound to one server/user pair, and are consumed once.
 */
class ProfileUnlockGrants(
	private val validityMillis: Long = 5 * 60_000L,
	private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
	private val monitor = Any()
	private var grant: ProfileUnlockGrant? = null

	fun grant(serverId: String, userId: String) = synchronized(monitor) {
		grant = ProfileUnlockGrant(serverId, userId, clock() + validityMillis)
	}

	fun isValid(serverId: String, userId: String): Boolean = synchronized(monitor) {
		grant.matches(serverId, userId, clock())
	}

	fun consume(serverId: String, userId: String): Boolean = synchronized(monitor) {
		val current = grant
		grant = null
		current.matches(serverId, userId, clock())
	}

	fun clear() = synchronized(monitor) {
		grant = null
	}

	private fun ProfileUnlockGrant?.matches(serverId: String, userId: String, nowMillis: Long) =
		this != null && this.serverId == serverId && this.userId == userId && nowMillis <= expiresAtMillis
}
