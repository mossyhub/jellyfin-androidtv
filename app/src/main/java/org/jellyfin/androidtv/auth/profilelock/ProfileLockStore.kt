package org.jellyfin.androidtv.auth.profilelock

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

class ProfileLockStore(context: Context) {
	private val preferences = context.getSharedPreferences("directional_profile_locks", Context.MODE_PRIVATE)
	private val verifier = DirectionalLockVerifier(::sign)

	fun hasLock(serverId: String, userId: String): Boolean = preferences.contains(key(serverId, userId))

	fun setLock(serverId: String, userId: String, sequence: List<Direction>) {
		preferences.edit().putString(key(serverId, userId), verifier.create(serverId, userId, sequence)).apply()
	}

	fun verify(serverId: String, userId: String, sequence: List<Direction>): Boolean {
		val credential = preferences.getString(key(serverId, userId), null) ?: return false
		return verifier.verify(serverId, userId, sequence, credential)
	}

	fun removeLock(serverId: String, userId: String) {
		preferences.edit()
			.remove(key(serverId, userId))
			.remove(failuresKey(serverId, userId))
			.remove(lockedUntilKey(serverId, userId))
			.apply()
	}

	fun getAttemptState(serverId: String, userId: String) = ProfileLockAttemptState(
		failures = preferences.getInt(failuresKey(serverId, userId), 0),
		lockedUntilMillis = preferences.getLong(lockedUntilKey(serverId, userId), 0L),
	)

	fun setAttemptState(serverId: String, userId: String, state: ProfileLockAttemptState) {
		preferences.edit()
			.putInt(failuresKey(serverId, userId), state.failures)
			.putLong(lockedUntilKey(serverId, userId), state.lockedUntilMillis)
			.apply()
	}

	private fun sign(payload: ByteArray): ByteArray = Mac.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256).run {
		init(getOrCreateKey())
		doFinal(payload)
	}

	private fun getOrCreateKey(): SecretKey {
		val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
		(keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

		return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE).run {
			init(
				KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
					.setDigests(KeyProperties.DIGEST_SHA256)
					.build()
			)
			generateKey()
		}
	}

	private fun key(serverId: String, userId: String) = "lock.$serverId.$userId"
	private fun failuresKey(serverId: String, userId: String) = "failures.$serverId.$userId"
	private fun lockedUntilKey(serverId: String, userId: String) = "locked_until.$serverId.$userId"

	private companion object {
		const val ANDROID_KEYSTORE = "AndroidKeyStore"
		const val KEY_ALIAS = "mossyfin_profile_directional_lock"
	}
}
