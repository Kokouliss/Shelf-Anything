package com.kokouliss.shelfanything.feature.shelves

import com.kokouliss.shelfanything.core.domain.model.Item
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The item that just left its shelf, kept until its Undo was offered. One for the whole app:
 * the removal happens on the item page, and the Undo shows on the shelf the person comes back to.
 */
@Singleton
internal class LastRemoval @Inject constructor() {
    val item = MutableStateFlow<Item?>(null)
}
