package org.jellyfin.androidtv.auth.profilelock

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import org.jellyfin.androidtv.auth.repository.SessionRepository
import timber.log.Timber

class ProfileAccessLifecycleObserver(
	private val preferences: ProfileLockPreferences,
	private val sessionRepository: SessionRepository,
	private val profileUnlockGrants: ProfileUnlockGrants,
	private val clock: () -> Long = System::currentTimeMillis,
) : DefaultLifecycleObserver {
	override fun onStart(owner: LifecycleOwner) {
		val backgroundedAt = preferences[ProfileLockPreferences.lastBackgroundedAtMillis].takeIf { it > 0 }
		if (preferences.policy().requiresSelectionOnForeground(backgroundedAt, clock())) {
			Timber.i("Profile access policy requires profile selection after returning to the app")
			sessionRepository.destroyCurrentSession()
		}
		preferences[ProfileLockPreferences.lastBackgroundedAtMillis] = 0L
	}

	override fun onStop(owner: LifecycleOwner) {
		profileUnlockGrants.clear()
		preferences[ProfileLockPreferences.lastBackgroundedAtMillis] = clock()
		if (preferences[ProfileLockPreferences.selectProfileWhenAppIsLeft]) {
			Timber.i("Profile access policy requires profile selection after leaving the app")
			sessionRepository.destroyCurrentSession()
		}
	}
}
