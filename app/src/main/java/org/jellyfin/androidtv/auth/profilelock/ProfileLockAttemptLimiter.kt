package org.jellyfin.androidtv.auth.profilelock

data class ProfileLockAttemptState(
	val failures: Int = 0,
	val lockedUntilMillis: Long = 0L,
)

class ProfileLockAttemptLimiter(
	private val maxFailures: Int = 5,
	private val lockoutMillis: Long = 30_000L,
	initialState: ProfileLockAttemptState = ProfileLockAttemptState(),
) {
	private var failures = initialState.failures
	private var lockedUntilMillis = initialState.lockedUntilMillis
	val state get() = ProfileLockAttemptState(failures, lockedUntilMillis)

	fun canAttempt(nowMillis: Long): Boolean = nowMillis >= lockedUntilMillis

	/** @return true when this failure starts a cooldown. */
	fun recordFailure(nowMillis: Long): Boolean {
		failures += 1
		if (failures < maxFailures) return false

		failures = 0
		lockedUntilMillis = nowMillis + lockoutMillis
		return true
	}

	fun reset() {
		failures = 0
		lockedUntilMillis = 0L
	}
}
