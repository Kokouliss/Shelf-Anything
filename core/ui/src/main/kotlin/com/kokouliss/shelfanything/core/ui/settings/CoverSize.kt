package com.kokouliss.shelfanything.core.ui.settings

import android.content.Context
import androidx.core.content.edit

private const val PREFERENCES = "look"
private const val KEY_COVER_SIZE = "cover_size"

/** How wide a cover may be on a shelf, which sets how many stand in a row. Chosen under Settings, kept on the phone. */
enum class CoverSize(val id: String, val widthDp: Int) {
    SMALL("small", 90),
    MEDIUM("medium", 120),
    LARGE("large", 170),
}

fun coverSize(context: Context): CoverSize {
    val id = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(KEY_COVER_SIZE, null)
    return CoverSize.entries.firstOrNull { it.id == id } ?: CoverSize.MEDIUM
}

fun saveCoverSize(context: Context, size: CoverSize) {
    context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit { putString(KEY_COVER_SIZE, size.id) }
}
