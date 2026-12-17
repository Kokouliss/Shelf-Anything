package com.kokouliss.shelfanything.feature.auth

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

/** The log file, under Settings. */
@Serializable
data object LogsKey : NavKey

fun EntryProviderScope<NavKey>.settingsEntries(onBack: () -> Unit, onOpenLogs: () -> Unit) {
    entry<SettingsKey> { SettingsRoute(onBack = onBack, onOpenLogs = onOpenLogs) }
    entry<LogsKey> { LogsRoute(onBack = onBack) }
}
