package org.jellyfin.androidtv.auth.profilelock

import java.security.MessageDigest

class DirectionalLockVerifier(
	private val signer: (ByteArray) -> ByteArray,
) {
	fun create(serverId: String, userId: String, sequence: List<Direction>): String =
		signer(payload(serverId, userId, sequence)).toHex()

	fun verify(
		serverId: String,
		userId: String,
		sequence: List<Direction>,
		storedCredential: String,
	): Boolean {
		val stored = storedCredential.hexToBytesOrNull() ?: return false
		val candidate = signer(payload(serverId, userId, sequence))
		return MessageDigest.isEqual(candidate, stored)
	}

	private fun payload(serverId: String, userId: String, sequence: List<Direction>) =
		"$serverId\u0000$userId\u0000${sequence.joinToString("") { it.name.first().toString() }}"
			.encodeToByteArray()
}

private fun ByteArray.toHex() = joinToString("") { byte -> "%02x".format(byte) }

private fun String.hexToBytesOrNull(): ByteArray? {
	if (length % 2 != 0 || any { it.digitToIntOrNull(16) == null }) return null
	return ByteArray(length / 2) { index ->
		substring(index * 2, index * 2 + 2).toInt(16).toByte()
	}
}
