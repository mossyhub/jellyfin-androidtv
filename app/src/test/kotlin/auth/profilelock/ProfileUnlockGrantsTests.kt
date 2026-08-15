package org.jellyfin.androidtv.auth.profilelock

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ProfileUnlockGrantsTests : FunSpec({
	test("a grant is profile-bound and consumed once") {
		var now = 1_000L
		val grants = ProfileUnlockGrants(clock = { now })

		grants.grant("server-a", "user-a")

		grants.isValid("server-a", "user-a") shouldBe true
		grants.isValid("server-a", "user-b") shouldBe false
		grants.consume("server-a", "user-b") shouldBe false
		grants.consume("server-a", "user-a") shouldBe false

		grants.grant("server-a", "user-a")
		grants.consume("server-a", "user-a") shouldBe true
		grants.consume("server-a", "user-a") shouldBe false
	}

	test("an expired or cleared grant cannot unlock a profile") {
		var now = 1_000L
		val grants = ProfileUnlockGrants(validityMillis = 5_000L, clock = { now })

		grants.grant("server-a", "user-a")
		now = 6_001L
		grants.isValid("server-a", "user-a") shouldBe false
		grants.consume("server-a", "user-a") shouldBe false

		grants.grant("server-a", "user-a")
		grants.clear()
		grants.consume("server-a", "user-a") shouldBe false
	}
})
