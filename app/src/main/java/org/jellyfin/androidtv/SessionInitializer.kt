package org.jellyfin.androidtv

import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.startup.AppInitializer
import androidx.startup.Initializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.profilelock.ProfileAccessLifecycleObserver
import org.jellyfin.androidtv.auth.profilelock.ProfileLockPreferences
import org.jellyfin.androidtv.auth.profilelock.ProfileLockStore
import org.jellyfin.androidtv.auth.profilelock.ProfileUnlockGrants
import org.jellyfin.androidtv.auth.store.AuthenticationPreferences
import org.jellyfin.androidtv.di.KoinInitializer
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior

@Suppress("unused")
class SessionInitializer : Initializer<Unit> {
	override fun create(context: Context) {
		val koin = AppInitializer.getInstance(context)
			.initializeComponent(KoinInitializer::class.java)
			.koin

		val sessionRepository = koin.get<SessionRepository>()
		val profileLockPreferences = koin.get<ProfileLockPreferences>()
		val authenticationPreferences = koin.get<AuthenticationPreferences>()
		val profileLockStore = koin.get<ProfileLockStore>()
		val profileUnlockGrants = koin.get<ProfileUnlockGrants>()
		val autoLoginProfile = when (authenticationPreferences[AuthenticationPreferences.autoLoginUserBehavior]) {
			UserSelectBehavior.LAST_USER ->
				authenticationPreferences[AuthenticationPreferences.lastServerId] to
					authenticationPreferences[AuthenticationPreferences.lastUserId]
			UserSelectBehavior.SPECIFIC_USER ->
				authenticationPreferences[AuthenticationPreferences.autoLoginServerId] to
					authenticationPreferences[AuthenticationPreferences.autoLoginUserId]
			UserSelectBehavior.DISABLED -> null
		}
		val autoLoginProfileIsLocked = autoLoginProfile?.let { (serverId, userId) ->
			serverId.isNotBlank() && userId.isNotBlank() && profileLockStore.hasLock(serverId, userId)
		} ?: false
		val policy = profileLockPreferences.policy()
		val backgroundedAt = profileLockPreferences[ProfileLockPreferences.lastBackgroundedAtMillis].takeIf { it > 0 }
		val requiresProfileSelection =
			policy.requiresSelectionOnColdStart(autoLoginProfileIsLocked) ||
				policy.requiresSelectionOnForeground(backgroundedAt, System.currentTimeMillis())
		profileLockPreferences[ProfileLockPreferences.lastBackgroundedAtMillis] = 0L
		val activationSnapshot = sessionRepository.beginSessionActivation()

		ProcessLifecycleOwner.get().lifecycle.addObserver(
			ProfileAccessLifecycleObserver(profileLockPreferences, sessionRepository, profileUnlockGrants)
		)

		// Restore the saved Jellyfin session only when the local profile policy allows it.
		ProcessLifecycleOwner.get().lifecycleScope.launch(Dispatchers.IO) {
			if (requiresProfileSelection) {
				sessionRepository.destroyCurrentSession()
			} else {
				sessionRepository.restoreSession(destroyOnly = false, activationSnapshot = activationSnapshot)
			}
		}
	}

	override fun dependencies() = listOf(KoinInitializer::class.java)
}
