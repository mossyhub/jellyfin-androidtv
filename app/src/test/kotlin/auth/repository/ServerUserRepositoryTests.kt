package org.jellyfin.androidtv.auth.repository

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.androidtv.auth.model.PrivateUser
import org.jellyfin.androidtv.auth.store.AuthenticationStore
import org.jellyfin.sdk.Jellyfin
import java.util.UUID

class ServerUserRepositoryTests : FunSpec({
	test("stored user deletion reports whether credential removal succeeded") {
		val store = mockk<AuthenticationStore>()
		val serverId = UUID.randomUUID()
		val userId = UUID.randomUUID()
		val user = PrivateUser(userId, serverId, "Parent", "token", null, 0)
		val repository = ServerUserRepositoryImpl(mockk<Jellyfin>(), store)

		every { store.removeUser(serverId, userId) } returns false
		repository.deleteStoredUser(user) shouldBe false

		every { store.removeUser(serverId, userId) } returns true
		repository.deleteStoredUser(user) shouldBe true
	}
})
