package com.kokouliss.shelfanything.feature.auth

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

/** The log file, under Settings. */
@Serializable
data object LogsKey : NavKey

/** Questions and answers, under Settings. */
@Serializable
data object HelpKey : NavKey

fun EntryProviderScope<NavKey>.settingsEntries(onBack: () -> Unit, onOpenLogs: () -> Unit, onOpenHelp: () -> Unit) {
    entry<SettingsKey> { SettingsRoute(onBack = onBack, onOpenLogs = onOpenLogs, onOpenHelp = onOpenHelp) }
    entry<LogsKey> { LogsRoute(onBack = onBack) }
    entry<HelpKey> { HelpScreen(onBack = onBack) }
}
