package org.jellyfin.androidtv.auth.profilelock

enum class Direction {
	UP,
	DOWN,
	LEFT,
	RIGHT,
}

/**
 * Collects a fixed-length direction sequence. Partial input is deliberately not exposed.
 */
class DirectionalSequenceRecorder(
	private val requiredLength: Int = DEFAULT_SEQUENCE_LENGTH,
) {
	private val directions = mutableListOf<Direction>()

	init {
		require(requiredLength > 0)
	}

	fun press(direction: Direction): List<Direction>? {
		directions += direction
		if (directions.size < requiredLength) return null

		return directions.toList().also { directions.clear() }
	}

	fun clear() = directions.clear()

	companion object {
		const val DEFAULT_SEQUENCE_LENGTH = 6
	}
}
