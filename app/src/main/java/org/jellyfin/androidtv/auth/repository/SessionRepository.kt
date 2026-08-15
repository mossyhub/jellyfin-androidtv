package org.jellyfin.androidtv.auth.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.auth.model.Server
import org.jellyfin.androidtv.auth.profilelock.ProfileLockStore
import org.jellyfin.androidtv.auth.profilelock.ProfileUnlockGrants
import org.jellyfin.androidtv.auth.store.AuthenticationPreferences
import org.jellyfin.androidtv.auth.store.AuthenticationStore
import org.jellyfin.androidtv.preference.PreferencesRepository
import org.jellyfin.androidtv.preference.TelemetryPreferences
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior.DISABLED
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior.LAST_USER
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior.SPECIFIC_USER
import org.jellyfin.androidtv.util.sdk.forUser
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.clientLogApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID

data class Session(
	val userId: UUID,
	val serverId: UUID,
	val accessToken: String,
)

fun isSameSession(current: Session?, requested: Session): Boolean = current == requested

enum class SessionRepositoryState {
	READY,
	RESTORING_SESSION,
	SWITCHING_SESSION,
}

interface SessionRepository {
	val currentSession: StateFlow<Session?>
	val state: StateFlow<SessionRepositoryState>

	fun beginSessionActivation(): Long
	suspend fun restoreSession(destroyOnly: Boolean, activationSnapshot: Long = beginSessionActivation())
	suspend fun switchCurrentSession(serverId: UUID, userId: UUID): Boolean
	fun destroyCurrentSession()
}

class SessionRepositoryImpl(
	private val authenticationPreferences: AuthenticationPreferences,
	private val authenticationStore: AuthenticationStore,
	private val profileLockStore: ProfileLockStore,
	private val profileUnlockGrants: ProfileUnlockGrants,
	private val jellyfin: Jellyfin,
	private val userApiClient: ApiClient,
	private val preferencesRepository: PreferencesRepository,
	private val defaultDeviceInfo: DeviceInfo,
	private val userRepository: UserRepository,
	private val serverRepository: ServerRepository,
	private val telemetryPreferences: TelemetryPreferences,
) : SessionRepository {
	private val currentSessionMutex = Mutex()
	private val activationFence = SessionActivationFence()
	private val _currentSession = MutableStateFlow<Session?>(null)
	override val currentSession = _currentSession.asStateFlow()
	private val _state = MutableStateFlow(SessionRepositoryState.READY)
	override val state = _state.asStateFlow()

	override fun beginSessionActivation(): Long = activationFence.beginActivation()

	override suspend fun restoreSession(destroyOnly: Boolean, activationSnapshot: Long): Unit = withContext(NonCancellable) {
		currentSessionMutex.withLock {
			if (!activationFence.isCurrent(activationSnapshot)) return@withLock
			Timber.i("Restoring session")

			activationFence.commitIfCurrent(activationSnapshot) {
				_state.value = SessionRepositoryState.RESTORING_SESSION
			}

			val alwaysAuthenticate = authenticationPreferences[AuthenticationPreferences.alwaysAuthenticate]
			val autoLoginBehavior = authenticationPreferences[AuthenticationPreferences.autoLoginUserBehavior]

			when {
				alwaysAuthenticate -> destroyCurrentSession()
				autoLoginBehavior == DISABLED -> destroyCurrentSession()
				autoLoginBehavior == LAST_USER && !destroyOnly -> setCurrentSession(createLastUserSession(), activationSnapshot)
				autoLoginBehavior == SPECIFIC_USER && !destroyOnly -> {
					val serverId = authenticationPreferences[AuthenticationPreferences.autoLoginServerId].toUUIDOrNull()
					val userId = authenticationPreferences[AuthenticationPreferences.autoLoginUserId].toUUIDOrNull()
					if (serverId != null && userId != null) setCurrentSession(createUserSession(serverId, userId), activationSnapshot)
				}
			}

			activationFence.commitIfCurrent(activationSnapshot) {
				_state.value = SessionRepositoryState.READY
			}
		}
	}

	override suspend fun switchCurrentSession(serverId: UUID, userId: UUID): Boolean = currentSessionMutex.withLock {
		switchCurrentSessionLocked(serverId, userId)
	}

	private suspend fun switchCurrentSessionLocked(serverId: UUID, userId: UUID): Boolean {
		val activationSnapshot = activationFence.beginActivation()

		activationFence.commitIfCurrent(activationSnapshot) {
			_state.value = SessionRepositoryState.SWITCHING_SESSION
		}
		Timber.i("Switching current session to user $userId")

		val session = createUserSession(serverId, userId)
		if (session == null) {
			Timber.w("Could not switch to non-existing session for user $userId")
			activationFence.commitIfCurrent(activationSnapshot) {
				_state.value = SessionRepositoryState.READY
			}
			return false
		}

		val switched = setCurrentSession(session, activationSnapshot)
		activationFence.commitIfCurrent(activationSnapshot) {
			_state.value = SessionRepositoryState.READY
		}
		return switched
	}

	override fun destroyCurrentSession() {
		Timber.i("Destroying current session and clearing live SDK credentials")

		activationFence.invalidate(::clearCurrentSessionState)
		profileUnlockGrants.clear()
	}

	private fun clearCurrentSessionState() {
		// Clearing only repository state leaves the singleton SDK client authenticated.
		// Remove its base URL and token before exposing the signed-out state.
		userApiClient.applySession(null)
		telemetryPreferences[TelemetryPreferences.crashReportToken] = ""
		telemetryPreferences[TelemetryPreferences.crashReportUrl] = ""
		userRepository.setCurrentUser(null)
		serverRepository.setCurrentServer(null)
		_currentSession.value = null
		_state.value = SessionRepositoryState.READY
	}

	private suspend fun setCurrentSession(session: Session?, activationSnapshot: Long): Boolean {
		if (!activationFence.isCurrent(activationSnapshot)) return false
		if (session == null) {
			destroyCurrentSession()
			return true
		}
		val serverId = session.serverId.toString()
		val userId = session.userId.toString()
		val requiresLocalUnlock = profileLockStore.hasLock(serverId, userId)
		if (requiresLocalUnlock && !profileUnlockGrants.isValid(serverId, userId)) {
			Timber.i("Refusing protected profile activation without a local directional-lock grant")
			return false
		}

		var server: Server? = null

		// Server, user and token all belong to the session identity.
		if (isSameSession(currentSession.value, session)) return true

		// Check if server version is supported
		server = serverRepository.getServer(session.serverId, true)
		if (server == null || !server.versionSupported || !activationFence.isCurrent(activationSnapshot)) return false

		// Update session after binding the apiclient settings
		val deviceInfo = defaultDeviceInfo.forUser(session.userId)
		Timber.i("Updating current session. userId=${session.userId} server=${server.serverVersion}")

		try {
			// Validate with an isolated client. The singleton client must not receive
			// candidate credentials until the activation wins the atomic commit.
			val candidateApi = jellyfin.createApi(server.address, deviceInfo = deviceInfo).apply {
				update(accessToken = session.accessToken)
			}
			val user = withContext(Dispatchers.IO) {
				candidateApi.userApi.getCurrentUser().content
			}
			val crashReportUrl = candidateApi.clientLogApi.logFileUrl()

			var locallyAuthorized = !requiresLocalUnlock
			val committed = activationFence.commitIfCurrent(activationSnapshot) {
				if (requiresLocalUnlock) locallyAuthorized = profileUnlockGrants.consume(serverId, userId)
				if (locallyAuthorized && userApiClient.applySession(session, deviceInfo)) {
					authenticationPreferences[AuthenticationPreferences.lastServerId] = session.serverId.toString()
					authenticationPreferences[AuthenticationPreferences.lastUserId] = session.userId.toString()
					userRepository.setCurrentUser(user)
					serverRepository.setCurrentServer(server)
					telemetryPreferences[TelemetryPreferences.crashReportUrl] = crashReportUrl
					telemetryPreferences[TelemetryPreferences.crashReportToken] = session.accessToken
					_currentSession.value = session
				}
			}
			if (!committed || !locallyAuthorized || currentSession.value != session) return false

			preferencesRepository.onSessionChanged()
			return true
		} catch (err: ApiClientException) {
			Timber.e(err, "Unable to authenticate: bad response when getting user info")
			activationFence.invalidateIfCurrent(activationSnapshot, ::clearCurrentSessionState)
			return false
		}
	}

	private fun createLastUserSession(): Session? {
		val lastUserId = authenticationPreferences[AuthenticationPreferences.lastUserId].toUUIDOrNull()
		val lastServerId = authenticationPreferences[AuthenticationPreferences.lastServerId].toUUIDOrNull()

		return if (lastUserId != null && lastServerId != null) createUserSession(lastServerId, lastUserId)
		else null
	}

	private fun createUserSession(serverId: UUID, userId: UUID): Session? {
		val account = authenticationStore.getUser(serverId, userId)
		if (account?.accessToken == null) return null

		return Session(
			userId = userId,
			serverId = serverId,
			accessToken = account.accessToken
		)
	}

	private fun ApiClient.applySession(session: Session?, newDeviceInfo: DeviceInfo = defaultDeviceInfo): Boolean {
		if (session == null) {
			update(
				baseUrl = null,
				accessToken = null,
				deviceInfo = newDeviceInfo,
			)
		} else {
			val server = authenticationStore.getServer(session.serverId)
				?: return false

			update(
				baseUrl = server.address,
				accessToken = session.accessToken,
				deviceInfo = newDeviceInfo,
			)
		}

		return true
	}
}
