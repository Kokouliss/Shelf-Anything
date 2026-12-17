package com.kokouliss.shelfanything.feature.shelves

import android.content.Context
import androidx.core.content.edit
import com.kokouliss.shelfanything.core.domain.model.Edition
import com.kokouliss.shelfanything.core.domain.model.ItemSort
import com.kokouliss.shelfanything.core.domain.model.Shelf

/** The flag filter above a shelf. */
internal enum class Flag { ALL, OWN, WANT, DONE }

/** The order and filters a shelf was left with, kept on the phone so the shelf opens as it was. */
internal class ShelfMemory(context: Context, shelf: Shelf) {
    private val prefs = context.getSharedPreferences("shelves", Context.MODE_PRIVATE)
    private val key = shelf.id

    var sort: ItemSort
        get() = ItemSort.fromId(prefs.getString("$key.sort", null))
        set(value) = prefs.edit { putString("$key.sort", value.id) }

    var flag: Flag
        get() = Flag.entries.firstOrNull { it.name == prefs.getString("$key.flag", null) } ?: Flag.ALL
        set(value) = prefs.edit { putString("$key.flag", value.name) }

    var edition: Edition?
        get() = Edition.fromId(prefs.getString("$key.edition", null))
        set(value) = prefs.edit { putString("$key.edition", value?.id) }
}
