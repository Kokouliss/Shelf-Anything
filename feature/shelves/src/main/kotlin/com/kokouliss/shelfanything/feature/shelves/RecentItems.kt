package com.kokouliss.shelfanything.feature.shelves

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_IDS = "ids"

/** How many covers Home shows under "Recently opened": one row, like a shelf's. */
private const val MAX_RECENT = 6

/** The items opened last, newest first, kept on the phone. Home shows their covers. */
@Singleton
internal class RecentItems @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("recent", Context.MODE_PRIVATE)
    private val _ids = MutableStateFlow(prefs.getString(KEY_IDS, null).orEmpty().split(',').filter { it.isNotEmpty() })

    val ids: StateFlow<List<String>> = _ids.asStateFlow()

    fun opened(id: String) {
        val ids = (listOf(id) + _ids.value - id).take(MAX_RECENT)
        _ids.value = ids
        prefs.edit { putString(KEY_IDS, ids.joinToString(",")) }
    }
}
