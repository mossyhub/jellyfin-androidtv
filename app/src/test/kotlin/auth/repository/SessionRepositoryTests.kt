package org.jellyfin.androidtv.auth.repository

import io.kotest.core.spec.style.FunSpec
import io.mockk.mockk
import io.mockk.verify
import org.jellyfin.androidtv.auth.store.AuthenticationPreferences
import org.jellyfin.androidtv.auth.store.AuthenticationStore
import org.jellyfin.androidtv.auth.profilelock.ProfileLockStore
import org.jellyfin.androidtv.auth.profilelock.ProfileUnlockGrants
import org.jellyfin.androidtv.preference.PreferencesRepository
import org.jellyfin.androidtv.preference.TelemetryPreferences
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.DeviceInfo

class SessionRepositoryTests : FunSpec({
	test("destroyCurrentSession clears the live SDK credentials and telemetry token") {
		val apiClient = mockk<ApiClient>(relaxed = true)
		val defaultDeviceInfo = mockk<DeviceInfo>(relaxed = true)
		val userRepository = mockk<UserRepository>(relaxed = true)
		val serverRepository = mockk<ServerRepository>(relaxed = true)
		val telemetryPreferences = mockk<TelemetryPreferences>(relaxed = true)
		val repository = SessionRepositoryImpl(
			authenticationPreferences = mockk<AuthenticationPreferences>(relaxed = true),
			authenticationStore = mockk<AuthenticationStore>(relaxed = true),
			profileLockStore = mockk<ProfileLockStore>(relaxed = true),
			profileUnlockGrants = mockk<ProfileUnlockGrants>(relaxed = true),
			jellyfin = mockk<Jellyfin>(relaxed = true),
			userApiClient = apiClient,
			preferencesRepository = mockk<PreferencesRepository>(relaxed = true),
			defaultDeviceInfo = defaultDeviceInfo,
			userRepository = userRepository,
			serverRepository = serverRepository,
			telemetryPreferences = telemetryPreferences,
		)

		repository.destroyCurrentSession()

		verify {
			apiClient.update(baseUrl = null, accessToken = null, deviceInfo = defaultDeviceInfo)
			telemetryPreferences[TelemetryPreferences.crashReportToken] = ""
			telemetryPreferences[TelemetryPreferences.crashReportUrl] = ""
			userRepository.setCurrentUser(null)
			serverRepository.setCurrentServer(null)
		}
	}
})
