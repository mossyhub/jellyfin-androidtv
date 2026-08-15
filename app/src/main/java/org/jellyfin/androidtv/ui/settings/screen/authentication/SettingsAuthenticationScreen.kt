package org.jellyfin.androidtv.ui.settings.screen.authentication

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.profilelock.ProfileLockPreferences
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.ServerUserRepository
import org.jellyfin.androidtv.auth.store.AuthenticationPreferences
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.form.Checkbox
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.compose.koinInject

@Composable
fun SettingsAuthenticationScreen(launchedFromLogin: Boolean = false) {
	val router = LocalRouter.current
	val serverRepository = koinInject<ServerRepository>()
	val serverUserRepository = koinInject<ServerUserRepository>()
	val authenticationPreferences = koinInject<AuthenticationPreferences>()
	val profileLockPreferences = koinInject<ProfileLockPreferences>()

	LaunchedEffect(serverRepository) { serverRepository.loadStoredServers() }

	val storedServers by serverRepository.storedServers.collectAsState()

	SettingsColumn {
		if (launchedFromLogin) item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.app_name).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_login)) },
			)
		} else item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.settings).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_login)) },
			)
		}

		item {
			var autoLoginUserBehavior by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginUserBehavior)
			var autoLoginServerId by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginServerId)
			var autoLoginUserId by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginUserId)
			val autoLoginServer = remember(storedServers, autoLoginServerId) {
				storedServers.find { server -> server.id == autoLoginServerId.toUUIDOrNull() }
			}
			val autoLoginUser = remember(autoLoginServer, autoLoginUserId) {
				val users = autoLoginServer?.let(serverUserRepository::getStoredServerUsers)
				users?.find { user -> user.id == autoLoginUserId.toUUIDOrNull() }
			}

			ListButton(
				headingContent = { Text(stringResource(R.string.auto_sign_in)) },
				captionContent = {
					when (autoLoginUserBehavior) {
						UserSelectBehavior.DISABLED -> Text(stringResource(R.string.user_picker_disable_title))
						UserSelectBehavior.LAST_USER -> Text(stringResource(R.string.user_picker_last_user_title))
						UserSelectBehavior.SPECIFIC_USER -> Text(autoLoginUser?.name ?: stringResource(R.string.loading))
					}
				},
				onClick = { router.push(Routes.AUTHENTICATION_AUTO_SIGN_IN) },
				modifier = Modifier.focusKey(Routes.AUTHENTICATION_AUTO_SIGN_IN)
			)
		}

		item {
			var sortBy by rememberPreference(authenticationPreferences, AuthenticationPreferences.sortBy)
			ListButton(
				headingContent = { Text(stringResource(R.string.sort_accounts_by)) },
				captionContent = { Text(stringResource(sortBy.nameRes)) },
				onClick = { router.push(Routes.AUTHENTICATION_SORT_BY) },
				modifier = Modifier.focusKey(Routes.AUTHENTICATION_SORT_BY)
			)
		}

		if (storedServers.isNotEmpty()) {
			item { ListSection(headingContent = { Text(stringResource(R.string.lbl_manage_servers)) }) }

			items(storedServers) { server ->
				ListButton(
					leadingContent = { Icon(painterResource(R.drawable.ic_house), contentDescription = null) },
					headingContent = { Text(server.name) },
					captionContent = { Text(server.address) },
					onClick = {
						router.push(
							route = Routes.AUTHENTICATION_SERVER,
							parameters = mapOf(
								"serverId" to server.id.toString(),
							),
						)
					},
					modifier = Modifier.focusKey("server_${server.id}")
				)
			}
		}

		// Disallow changing the "always authenticate" option from the login screen
		// because that could allow a kid to disable the function to access a parent's account
		if (!launchedFromLogin) {
			item { ListSection(headingContent = { Text(stringResource(R.string.profile_lock_settings)) }) }

			item {
				var selectOnStartup by rememberPreference(profileLockPreferences, ProfileLockPreferences.selectProfileOnStartup)
				ListButton(
					headingContent = { Text(stringResource(R.string.select_profile_on_startup)) },
					trailingContent = { Checkbox(checked = selectOnStartup) },
					captionContent = { Text(stringResource(R.string.select_profile_on_startup_description)) },
					onClick = { selectOnStartup = !selectOnStartup },
					modifier = Modifier.focusKey("select_profile_on_startup")
				)
			}

			item {
				var selectWhenLeft by rememberPreference(profileLockPreferences, ProfileLockPreferences.selectProfileWhenAppIsLeft)
				ListButton(
					headingContent = { Text(stringResource(R.string.select_profile_when_app_is_left)) },
					trailingContent = { Checkbox(checked = selectWhenLeft) },
					captionContent = { Text(stringResource(R.string.select_profile_when_app_is_left_description)) },
					onClick = { selectWhenLeft = !selectWhenLeft },
					modifier = Modifier.focusKey("select_profile_when_app_is_left")
				)
			}

			item {
				var timeoutMinutes by rememberPreference(profileLockPreferences, ProfileLockPreferences.backgroundTimeoutMinutes)
				val timeoutValues = listOf(0, 5, 15, 30, 60)
				ListButton(
					headingContent = { Text(stringResource(R.string.profile_background_timeout)) },
					captionContent = {
						Text(
							if (timeoutMinutes == 0) stringResource(R.string.profile_background_timeout_off)
							else stringResource(R.string.profile_background_timeout_minutes, timeoutMinutes)
						)
					},
					onClick = {
						val index = timeoutValues.indexOf(timeoutMinutes).takeIf { it >= 0 } ?: 0
						timeoutMinutes = timeoutValues[(index + 1) % timeoutValues.size]
					},
					modifier = Modifier.focusKey("profile_background_timeout")
				)
			}

			item { ListSection(headingContent = { Text(stringResource(R.string.advanced_settings)) }) }

			item {
				var alwaysAuthenticate by rememberPreference(authenticationPreferences, AuthenticationPreferences.alwaysAuthenticate)
				ListButton(
					headingContent = { Text(stringResource(R.string.always_authenticate)) },
					trailingContent = { Checkbox(checked = alwaysAuthenticate) },
					captionContent = { Text(stringResource(R.string.always_authenticate_description)) },
					onClick = { alwaysAuthenticate = !alwaysAuthenticate },
					modifier = Modifier.focusKey("always_authenticate")
				)
			}
		}

		if (launchedFromLogin) item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_jellyfin), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
				onClick = { router.push(Routes.ABOUT, mapOf("fromLogin" to "true")) },
				modifier = Modifier.focusKey(Routes.ABOUT)
			)
		}
	}
}
