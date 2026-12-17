package com.kokouliss.shelfanything

import app.cash.turbine.test
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.User
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ShelvesPickedTest {

    @Test
    fun afterASignInTheAnswerWaitsForTheStore() = runTest {
        val user = MutableStateFlow<User?>(null)
        val shelves = MutableSharedFlow<Set<Shelf>?>()
        shelvesPicked(user, shelves).test {
            assertNull(awaitItem())
            user.value = User("u1", "Panos", null)
            // Not false: false would show the shelf picker before the store answered.
            assertNull(awaitItem())
            shelves.emit(Shelf.DEFAULT)
            assertEquals(true, awaitItem())
            shelves.emit(null)
            assertEquals(false, awaitItem())
        }
    }
}
