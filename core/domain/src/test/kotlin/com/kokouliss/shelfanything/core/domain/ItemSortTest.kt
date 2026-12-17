package com.kokouliss.shelfanything.core.domain

import com.kokouliss.shelfanything.core.domain.model.Item
import com.kokouliss.shelfanything.core.domain.model.ItemSort
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.sortItems
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemSortTest {

    private val dune = Item("1", Shelf.BOOKS, "Dune", "Frank Herbert", 1965, createdAt = 3)
    private val alien = Item("2", Shelf.BOOKS, "alien", "", 1979, createdAt = 2)
    private val blue = Item("3", Shelf.BOOKS, "Blue", "Zadie Smith", null, createdAt = 1)
    private val newestFirst = listOf(dune, alien, blue)

    @Test
    fun addedKeepsTheStoreOrder() = assertEquals(newestFirst, sortItems(newestFirst, ItemSort.ADDED))

    @Test
    fun titleIgnoresCase() = assertEquals(listOf(alien, blue, dune), sortItems(newestFirst, ItemSort.TITLE))

    @Test
    fun missingCreatorAndYearGoLast() {
        assertEquals(listOf(dune, blue, alien), sortItems(newestFirst, ItemSort.CREATOR))
        assertEquals(listOf(dune, alien, blue), sortItems(newestFirst, ItemSort.YEAR))
    }

    @Test
    fun unknownIdFallsBackToAdded() = assertEquals(ItemSort.ADDED, ItemSort.fromId("by_colour"))
}
