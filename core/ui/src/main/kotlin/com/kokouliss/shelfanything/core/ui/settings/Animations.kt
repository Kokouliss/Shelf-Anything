package com.kokouliss.shelfanything.core.ui.settings

import android.content.Context
import androidx.core.content.edit

private const val PREFERENCES = "motion"
private const val KEY_ANIMATIONS_OFF = "animations_off"

/**
 * Whether this phone wants the app still even though the phone itself animates: the same as the
 * phone's "remove animations" setting, for this app alone. Chosen under Settings, kept on the phone.
 */
fun animationsOff(context: Context): Boolean = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY_ANIMATIONS_OFF, false)

fun saveAnimationsOff(context: Context, off: Boolean) {
    context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit { putBoolean(KEY_ANIMATIONS_OFF, off) }
}
