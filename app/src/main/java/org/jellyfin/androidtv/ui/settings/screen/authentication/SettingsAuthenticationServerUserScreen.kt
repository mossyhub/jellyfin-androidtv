package org.jellyfin.androidtv.ui.settings.screen.authentication

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.profilelock.DirectionalLockActivity
import org.jellyfin.androidtv.auth.profilelock.ProfileLockStore
import org.jellyfin.androidtv.auth.repository.AuthenticationRepository
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.ServerUserRepository
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.koin.compose.koinInject
import java.util.UUID

@Composable
fun SettingsAuthenticationServerUserScreen(serverId: UUID, userId: UUID) {
	val router = LocalRouter.current
	val lifecycleScope = LocalLifecycleOwner.current.lifecycleScope
	val serverRepository = koinInject<ServerRepository>()
	val serverUserRepository = koinInject<ServerUserRepository>()
	val authenticationRepository = koinInject<AuthenticationRepository>()
	val profileLockStore = koinInject<ProfileLockStore>()
	val context = LocalContext.current

	LaunchedEffect(serverRepository) { serverRepository.loadStoredServers() }

	val server by remember(serverRepository.storedServers) {
		serverRepository.storedServers.map { it.find { server -> server.id == serverId } }
	}.collectAsState(null)

	val user = remember(server) { server?.let(serverUserRepository::getStoredServerUsers)?.find { user -> user.id == userId } }
	var lockConfigured by remember(serverId, userId) {
		mutableStateOf(profileLockStore.hasLock(serverId.toString(), userId.toString()))
	}
	var pendingProfileRemoval by remember(serverId, userId) { mutableStateOf(false) }
	var pendingSignOut by remember(serverId, userId) { mutableStateOf(false) }
	val lockEditor = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
		val removeProfile = pendingProfileRemoval.also { pendingProfileRemoval = false }
		val signOut = pendingSignOut.also { pendingSignOut = false }
		if (result.resultCode == Activity.RESULT_OK) {
			if (removeProfile) {
				lifecycleScope.launch {
					if (user != null) {
						if (serverUserRepository.deleteStoredUser(user)) {
							profileLockStore.removeLock(serverId.toString(), userId.toString())
							router.back()
						}
					}
				}
			} else if (signOut) {
				lifecycleScope.launch {
					if (user != null && authenticationRepository.logout(user)) router.back()
				}
			} else {
				lockConfigured = profileLockStore.hasLock(serverId.toString(), userId.toString())
			}
		}
	}

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(server?.name?.uppercase().orEmpty()) },
				headingContent = { Text(user?.name.orEmpty()) },
			)
		}

		item {
			ListButton(
				headingContent = {
					Text(stringResource(if (lockConfigured) R.string.directional_lock_change else R.string.directional_lock_set))
				},
				captionContent = { Text(stringResource(R.string.directional_lock_description)) },
				onClick = {
					lockEditor.launch(DirectionalLockActivity.setIntent(context, serverId.toString(), userId.toString()))
				},
				modifier = Modifier.focusKey("directional_lock_set")
			)
		}

		if (lockConfigured) item {
			ListButton(
				headingContent = { Text(stringResource(R.string.directional_lock_remove)) },
				onClick = {
					lockEditor.launch(DirectionalLockActivity.removeIntent(context, serverId.toString(), userId.toString()))
				},
				modifier = Modifier.focusKey("directional_lock_remove")
			)
		}

		item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_logout), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.lbl_sign_out)) },
				captionContent = { Text(stringResource(R.string.lbl_sign_out_content)) },
				onClick = {
					if (lockConfigured) {
						pendingSignOut = true
						lockEditor.launch(DirectionalLockActivity.verifyIntent(context, serverId.toString(), userId.toString()))
					} else {
						lifecycleScope.launch {
							if (user != null && authenticationRepository.logout(user)) router.back()
						}
					}
				},
				modifier = Modifier.focusKey("sign_out")
			)
		}

		item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.lbl_remove)) },
				captionContent = { Text(stringResource(R.string.lbl_remove_user_content)) },
				onClick = {
					if (lockConfigured) {
						pendingProfileRemoval = true
						lockEditor.launch(DirectionalLockActivity.verifyIntent(context, serverId.toString(), userId.toString()))
					} else {
						lifecycleScope.launch {
							if (user != null) {
								if (serverUserRepository.deleteStoredUser(user)) router.back()
							}
						}
					}
				},
				modifier = Modifier.focusKey("remove")
			)
		}
	}
}
