package org.jellyfin.androidtv.auth.profilelock

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DirectionalSequenceRecorderTests : FunSpec({
	test("six directional presses complete a sequence without exposing partial input") {
		val recorder = DirectionalSequenceRecorder(requiredLength = 6)

		recorder.press(Direction.UP) shouldBe null
		recorder.press(Direction.LEFT) shouldBe null
		recorder.press(Direction.DOWN) shouldBe null
		recorder.press(Direction.RIGHT) shouldBe null
		recorder.press(Direction.UP) shouldBe null
		recorder.press(Direction.DOWN) shouldBe listOf(
			Direction.UP,
			Direction.LEFT,
			Direction.DOWN,
			Direction.RIGHT,
			Direction.UP,
			Direction.DOWN,
		)
	}

	test("a completed recorder starts a fresh attempt") {
		val recorder = DirectionalSequenceRecorder(requiredLength = 2)

		recorder.press(Direction.UP)
		recorder.press(Direction.DOWN) shouldBe listOf(Direction.UP, Direction.DOWN)
		recorder.press(Direction.LEFT) shouldBe null
		recorder.press(Direction.RIGHT) shouldBe listOf(Direction.LEFT, Direction.RIGHT)
	}
})
