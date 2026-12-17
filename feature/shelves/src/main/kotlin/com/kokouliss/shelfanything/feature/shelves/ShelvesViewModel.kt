package com.kokouliss.shelfanything.feature.shelves

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kokouliss.shelfanything.core.domain.model.Item
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.repository.ItemRepository
import com.kokouliss.shelfanything.core.domain.repository.ShelfRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The whole collection and the shelves that are switched on: the home, shelf and first-launch screens share it. */
@HiltViewModel
internal class ShelvesViewModel @Inject constructor(
    private val itemRepository: ItemRepository,
    private val shelfRepository: ShelfRepository,
    private val lastRemoval: LastRemoval,
    recentItems: RecentItems,
) : ViewModel() {

    /** The items opened last, newest first, without any that left the collection since. */
    val recent: StateFlow<List<Item>> = combine(itemRepository.items, recentItems.ids) { items, ids ->
        ids.mapNotNull { id -> items.firstOrNull { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until the first answer from the store arrives. */
    val items: StateFlow<List<Item>?> = itemRepository.items.map<List<Item>, List<Item>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val enabledShelves: StateFlow<Set<Shelf>> = shelfRepository.enabledShelves.map { it ?: Shelf.DEFAULT }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Shelf.DEFAULT)

    fun setEnabledShelves(shelves: Set<Shelf>) {
        viewModelScope.launch { shelfRepository.setEnabledShelves(shelves) }
    }

    /** The item that just left a shelf, while its Undo is on offer. */
    val removed: StateFlow<Item?> = lastRemoval.item.asStateFlow()

    /** Puts [item] back on its shelf as it was, comments and all. */
    fun undoRemoval(item: Item) {
        lastRemoval.item.value = null
        viewModelScope.launch { itemRepository.update(item) }
    }

    /** The Undo was offered and not taken, or the shelf was left. */
    fun removalShown() {
        lastRemoval.item.value = null
    }
}
