package org.jellyfin.androidtv.auth.repository

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.UUID

class SessionIdentityTests : FunSpec({
	val userId = UUID.randomUUID()
	val serverA = UUID.randomUUID()
	val serverB = UUID.randomUUID()

	test("same user UUID on different servers is not the same session") {
		val current = Session(userId, serverA, "token-a")
		val requested = Session(userId, serverB, "token-b")

		isSameSession(current, requested) shouldBe false
	}

	test("a changed token is not the same session") {
		val current = Session(userId, serverA, "token-a")
		val requested = Session(userId, serverA, "token-b")

		isSameSession(current, requested) shouldBe false
	}

	test("all session identity fields must match") {
		val current = Session(userId, serverA, "token-a")

		isSameSession(current, current.copy()) shouldBe true
		isSameSession(null, current) shouldBe false
	}
})
