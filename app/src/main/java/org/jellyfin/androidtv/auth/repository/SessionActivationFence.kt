package org.jellyfin.androidtv.auth.repository

/**
 * Makes session invalidation dominate asynchronous restore/authentication work.
 * A commit and an invalidation are serialized on the same monitor.
 */
class SessionActivationFence {
	private val monitor = Any()
	private var generation = 0L

	fun beginActivation(): Long = synchronized(monitor) {
		generation += 1
		generation
	}

	fun isCurrent(snapshot: Long): Boolean = synchronized(monitor) { snapshot == generation }

	fun invalidate(action: () -> Unit = {}) = synchronized(monitor) {
		generation += 1
		action()
	}

	fun invalidateIfCurrent(snapshot: Long, action: () -> Unit): Boolean = synchronized(monitor) {
		if (snapshot != generation) return@synchronized false
		generation += 1
		action()
		true
	}

	fun commitIfCurrent(snapshot: Long, action: () -> Unit): Boolean = synchronized(monitor) {
		if (snapshot != generation) return@synchronized false
		action()
		true
	}
}
