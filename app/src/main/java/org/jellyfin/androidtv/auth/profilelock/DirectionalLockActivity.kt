package org.jellyfin.androidtv.auth.profilelock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.util.applyTheme
import org.koin.android.ext.android.inject

class DirectionalLockActivity : FragmentActivity() {
	private enum class Mode { VERIFY, SET, REMOVE }
	private enum class Phase { VERIFY_CURRENT, ENTER_NEW, CONFIRM_NEW }

	private val lockStore: ProfileLockStore by inject()
	private val recorder = DirectionalSequenceRecorder()
	private lateinit var attemptLimiter: ProfileLockAttemptLimiter
	private lateinit var serverId: String
	private lateinit var userId: String
	private lateinit var mode: Mode
	private lateinit var phase: Phase
	private var firstSequence: List<Direction>? = null
	private lateinit var title: TextView
	private lateinit var message: TextView

	override fun onCreate(savedInstanceState: Bundle?) {
		applyTheme()
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_directional_lock)

		serverId = intent.getStringExtra(EXTRA_SERVER_ID) ?: return cancel()
		userId = intent.getStringExtra(EXTRA_USER_ID) ?: return cancel()
		mode = intent.getStringExtra(EXTRA_MODE)?.let(Mode::valueOf) ?: return cancel()
		attemptLimiter = ProfileLockAttemptLimiter(initialState = lockStore.getAttemptState(serverId, userId))
		title = findViewById(R.id.directional_lock_title)
		message = findViewById(R.id.directional_lock_message)
		findViewById<View>(R.id.directional_lock_root).requestFocus()

		phase = when (mode) {
			Mode.VERIFY, Mode.REMOVE -> Phase.VERIFY_CURRENT
			Mode.SET -> if (lockStore.hasLock(serverId, userId)) Phase.VERIFY_CURRENT else Phase.ENTER_NEW
		}
		showPhase()
	}

	override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
		val direction = keyCode.toDirection() ?: return super.onKeyDown(keyCode, event)
		if (event.repeatCount > 0) return true
		if (!attemptLimiter.canAttempt(System.currentTimeMillis())) return true
		recorder.press(direction)?.let(::onSequenceEntered)
		return true
	}

	private fun onSequenceEntered(sequence: List<Direction>) {
		when (phase) {
			Phase.VERIFY_CURRENT -> {
				if (!lockStore.verify(serverId, userId, sequence)) {
					val locked = attemptLimiter.recordFailure(System.currentTimeMillis())
					lockStore.setAttemptState(serverId, userId, attemptLimiter.state)
					message.setText(if (locked) R.string.directional_lock_cooldown else R.string.directional_lock_incorrect)
					return
				}
				attemptLimiter.reset()
				lockStore.setAttemptState(serverId, userId, attemptLimiter.state)
				when (mode) {
					Mode.VERIFY -> complete()
					Mode.REMOVE -> {
						lockStore.removeLock(serverId, userId)
						complete()
					}
					Mode.SET -> {
						phase = Phase.ENTER_NEW
						showPhase()
					}
				}
			}
			Phase.ENTER_NEW -> {
				firstSequence = sequence
				phase = Phase.CONFIRM_NEW
				showPhase()
			}
			Phase.CONFIRM_NEW -> {
				if (sequence != firstSequence) {
					firstSequence = null
					phase = Phase.ENTER_NEW
					message.setText(R.string.directional_lock_mismatch)
					return
				}
				lockStore.setLock(serverId, userId, sequence)
				complete()
			}
		}
	}

	private fun showPhase() {
		when (phase) {
			Phase.VERIFY_CURRENT -> {
				title.setText(R.string.directional_lock_enter_title)
				message.setText(R.string.directional_lock_enter_message)
			}
			Phase.ENTER_NEW -> {
				title.setText(R.string.directional_lock_create_title)
				message.setText(R.string.directional_lock_create_message)
			}
			Phase.CONFIRM_NEW -> {
				title.setText(R.string.directional_lock_repeat_title)
				message.setText(R.string.directional_lock_repeat_message)
			}
		}
	}

	private fun complete() {
		setResult(Activity.RESULT_OK)
		finish()
	}

	private fun cancel() {
		setResult(Activity.RESULT_CANCELED)
		finish()
	}

	companion object {
		private const val EXTRA_SERVER_ID = "server_id"
		private const val EXTRA_USER_ID = "user_id"
		private const val EXTRA_MODE = "mode"

		fun verifyIntent(context: Context, serverId: String, userId: String) = intent(context, serverId, userId, Mode.VERIFY)
		fun setIntent(context: Context, serverId: String, userId: String) = intent(context, serverId, userId, Mode.SET)
		fun removeIntent(context: Context, serverId: String, userId: String) = intent(context, serverId, userId, Mode.REMOVE)

		private fun intent(context: Context, serverId: String, userId: String, mode: Mode) =
			Intent(context, DirectionalLockActivity::class.java).apply {
				putExtra(EXTRA_SERVER_ID, serverId)
				putExtra(EXTRA_USER_ID, userId)
				putExtra(EXTRA_MODE, mode.name)
			}
	}
}

private fun Int.toDirection(): Direction? = when (this) {
	KeyEvent.KEYCODE_DPAD_UP -> Direction.UP
	KeyEvent.KEYCODE_DPAD_DOWN -> Direction.DOWN
	KeyEvent.KEYCODE_DPAD_LEFT -> Direction.LEFT
	KeyEvent.KEYCODE_DPAD_RIGHT -> Direction.RIGHT
	else -> null
}
