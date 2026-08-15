package org.jellyfin.androidtv.auth.profilelock

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ProfileLockAttemptLimiterTests : FunSpec({
	test("five failed sequences start a thirty second cooldown") {
		val limiter = ProfileLockAttemptLimiter(maxFailures = 5, lockoutMillis = 30_000)

		repeat(4) { limiter.recordFailure(nowMillis = 1_000) shouldBe false }
		limiter.canAttempt(nowMillis = 1_001) shouldBe true
		limiter.recordFailure(nowMillis = 1_000) shouldBe true
		limiter.canAttempt(nowMillis = 30_999) shouldBe false
		limiter.canAttempt(nowMillis = 31_000) shouldBe true
	}

	test("a successful sequence clears accumulated failures") {
		val limiter = ProfileLockAttemptLimiter(maxFailures = 2, lockoutMillis = 30_000)

		limiter.recordFailure(nowMillis = 1_000)
		limiter.reset()
		limiter.recordFailure(nowMillis = 2_000) shouldBe false
	}

	test("cooldown state survives recreating the lock screen") {
		val first = ProfileLockAttemptLimiter(maxFailures = 2, lockoutMillis = 30_000)
		first.recordFailure(nowMillis = 1_000)
		first.recordFailure(nowMillis = 1_000)

		val restored = ProfileLockAttemptLimiter(
			maxFailures = 2,
			lockoutMillis = 30_000,
			initialState = first.state,
		)

		restored.canAttempt(nowMillis = 30_999) shouldBe false
		restored.canAttempt(nowMillis = 31_000) shouldBe true
	}
})
