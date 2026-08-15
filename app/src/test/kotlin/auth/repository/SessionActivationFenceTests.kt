package org.jellyfin.androidtv.auth.repository

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SessionActivationFenceTests : FunSpec({
	test("an activation started before invalidation cannot commit") {
		val fence = SessionActivationFence()
		val activation = fence.beginActivation()

		fence.invalidate()

		var committed = false
		fence.commitIfCurrent(activation) { committed = true } shouldBe false
		committed shouldBe false
	}

	test("the current activation commits atomically") {
		val fence = SessionActivationFence()
		val activation = fence.beginActivation()

		var committed = false
		fence.commitIfCurrent(activation) { committed = true } shouldBe true
		committed shouldBe true
	}

	test("a newer activation supersedes an older activation") {
		val fence = SessionActivationFence()
		val older = fence.beginActivation()
		val newer = fence.beginActivation()

		fence.commitIfCurrent(older) { error("stale activation committed") } shouldBe false
		fence.commitIfCurrent(newer) { } shouldBe true
	}
})
