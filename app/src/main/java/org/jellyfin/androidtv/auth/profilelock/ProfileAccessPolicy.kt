package org.jellyfin.androidtv.auth.profilelock

data class ProfileAccessPolicy(
	val selectProfileOnStartup: Boolean,
	val selectProfileWhenAppIsLeft: Boolean,
	val backgroundTimeoutMillis: Long,
) {
	fun requiresSelectionOnColdStart(profileHasDirectionalLock: Boolean = false): Boolean =
		selectProfileOnStartup || profileHasDirectionalLock

	fun requiresSelectionOnForeground(backgroundedAtMillis: Long?, nowMillis: Long): Boolean {
		if (backgroundedAtMillis == null) return false
		if (selectProfileWhenAppIsLeft) return true
		if (backgroundTimeoutMillis <= 0) return false
		return nowMillis - backgroundedAtMillis >= backgroundTimeoutMillis
	}
}
