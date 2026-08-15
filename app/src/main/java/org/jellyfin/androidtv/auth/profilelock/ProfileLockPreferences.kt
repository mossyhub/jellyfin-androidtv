package org.jellyfin.androidtv.auth.profilelock

import android.content.Context
import org.jellyfin.preference.booleanPreference
import org.jellyfin.preference.intPreference
import org.jellyfin.preference.longPreference
import org.jellyfin.preference.store.SharedPreferenceStore

class ProfileLockPreferences(context: Context) : SharedPreferenceStore(
	sharedPreferences = context.getSharedPreferences("profile_lock", Context.MODE_PRIVATE)
) {
	fun policy() = ProfileAccessPolicy(
		selectProfileOnStartup = this[selectProfileOnStartup],
		selectProfileWhenAppIsLeft = this[selectProfileWhenAppIsLeft],
		backgroundTimeoutMillis = this[backgroundTimeoutMinutes].toLong() * 60_000L,
	)

	companion object {
		val selectProfileOnStartup = booleanPreference("select_profile_on_startup", true)
		val selectProfileWhenAppIsLeft = booleanPreference("select_profile_when_app_is_left", true)
		val backgroundTimeoutMinutes = intPreference("background_timeout_minutes", 0)
		val lastBackgroundedAtMillis = longPreference("last_backgrounded_at_millis", 0L)
	}
}
