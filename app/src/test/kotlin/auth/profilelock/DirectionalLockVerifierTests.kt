package org.jellyfin.androidtv.auth.profilelock

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.security.MessageDigest

class DirectionalLockVerifierTests : FunSpec({
	val signer: (ByteArray) -> ByteArray = { MessageDigest.getInstance("SHA-256").digest(it) }
	val verifier = DirectionalLockVerifier(signer)
	val sequence = listOf(Direction.UP, Direction.LEFT, Direction.DOWN, Direction.RIGHT, Direction.UP, Direction.DOWN)

	test("stored lock verifies only the same profile and sequence") {
		val credential = verifier.create("server-a", "user-a", sequence)

		verifier.verify("server-a", "user-a", sequence, credential) shouldBe true
		verifier.verify("server-a", "user-b", sequence, credential) shouldBe false
		verifier.verify("server-a", "user-a", sequence.reversed(), credential) shouldBe false
	}

	test("credential comparison rejects malformed stored values") {
		verifier.verify("server-a", "user-a", sequence, "not-base64") shouldBe false
	}
})
