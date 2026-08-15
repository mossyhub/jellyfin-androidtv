package org.jellyfin.androidtv.auth.profilelock

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.minutes

class ProfileAccessPolicyTests : FunSpec({
	test("cold startup requires profile selection when configured") {
		ProfileAccessPolicy(
			selectProfileOnStartup = true,
			selectProfileWhenAppIsLeft = false,
			backgroundTimeoutMillis = 0,
		).requiresSelectionOnColdStart() shouldBe true
	}

	test("a protected auto-login profile cannot bypass its directional lock") {
		ProfileAccessPolicy(
			selectProfileOnStartup = false,
			selectProfileWhenAppIsLeft = false,
			backgroundTimeoutMillis = 0,
		).requiresSelectionOnColdStart(profileHasDirectionalLock = true) shouldBe true
	}

	test("returning immediately does not trigger a configured background timeout") {
		val policy = ProfileAccessPolicy(
			selectProfileOnStartup = false,
			selectProfileWhenAppIsLeft = false,
			backgroundTimeoutMillis = 15.minutes.inWholeMilliseconds,
		)

		policy.requiresSelectionOnForeground(backgroundedAtMillis = 1_000, nowMillis = 2_000) shouldBe false
	}

	test("returning after the background timeout requires profile selection") {
		val policy = ProfileAccessPolicy(
			selectProfileOnStartup = false,
			selectProfileWhenAppIsLeft = false,
			backgroundTimeoutMillis = 15.minutes.inWholeMilliseconds,
		)

		policy.requiresSelectionOnForeground(
			backgroundedAtMillis = 1_000,
			nowMillis = 1_000 + 15.minutes.inWholeMilliseconds,
		) shouldBe true
	}

	test("leave-app policy requires selection on every foreground return") {
		ProfileAccessPolicy(
			selectProfileOnStartup = false,
			selectProfileWhenAppIsLeft = true,
			backgroundTimeoutMillis = 0,
		).requiresSelectionOnForeground(backgroundedAtMillis = 1_000, nowMillis = 1_001) shouldBe true
	}

	test("active use is not evaluated by the background policy") {
		ProfileAccessPolicy(
			selectProfileOnStartup = false,
			selectProfileWhenAppIsLeft = false,
			backgroundTimeoutMillis = 15.minutes.inWholeMilliseconds,
		).requiresSelectionOnForeground(backgroundedAtMillis = null, nowMillis = Long.MAX_VALUE) shouldBe false
	}
})
