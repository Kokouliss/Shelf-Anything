package com.kokouliss.shelfanything.core.domain.model

import java.text.Collator

/** The order of a shelf. [ADDED] is the store's own order, newest first. */
enum class ItemSort(val id: String) {
    ADDED("added"),
    TITLE("title"),
    CREATOR("creator"),
    YEAR("year"),
    ;

    companion object {
        fun fromId(id: String?): ItemSort = entries.firstOrNull { it.id == id } ?: ADDED
    }
}

/** [items] in [sort] order. Words sort as the phone's language does; an item without a creator or a year goes last. */
fun sortItems(items: List<Item>, sort: ItemSort): List<Item> {
    val words = Collator.getInstance()
    val byTitle = compareBy<Item, String>(words) { it.title }
    return when (sort) {
        ItemSort.ADDED -> items
        ItemSort.TITLE -> items.sortedWith(byTitle)
        ItemSort.CREATOR -> items.sortedWith(compareBy<Item> { it.creator.isBlank() }.thenBy(words) { it.creator }.then(byTitle))
        ItemSort.YEAR -> items.sortedWith(compareBy<Item, Int?>(nullsLast(naturalOrder())) { it.year }.then(byTitle))
    }
}
