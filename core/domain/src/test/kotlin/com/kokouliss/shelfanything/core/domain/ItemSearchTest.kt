package com.kokouliss.shelfanything.core.domain

import com.kokouliss.shelfanything.core.domain.model.Item
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.matches
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItemSearchTest {

    private val poems = Item("1", Shelf.BOOKS, "Ποιήματα", "Κ. Π. Καβάφης")
    private val dune = Item("2", Shelf.BOOKS, "Dune", "Frank Herbert")

    @Test
    fun ignoresCaseAndAccents() {
        assertTrue(poems.matches("καβαφης"))
        assertTrue(poems.matches("ΠΟΙΗΜΑΤΑ"))
        assertTrue(dune.matches("herbert"))
        assertTrue(dune.matches(" dune "))
    }

    @Test
    fun blankMatchesAllAndOtherWordsNothing() {
        assertTrue(dune.matches("  "))
        assertFalse(dune.matches("Herbert, Frank"))
        assertFalse(poems.matches("dune"))
    }
}
