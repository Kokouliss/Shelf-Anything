package com.kokouliss.shelfanything

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.kokouliss.shelfanything.core.data.log.AppLog
import com.kokouliss.shelfanything.core.ui.settings.installedFromPlay
import com.kokouliss.shelfanything.core.ui.settings.postponeRating
import com.kokouliss.shelfanything.core.ui.settings.ratingAnswered
import com.kokouliss.shelfanything.core.ui.settings.ratingDueNow

/**
 * Two weeks into using the app, a request to rate it on Google Play. "Later" asks again in two
 * weeks, three times at most; "Rate it" never asks again. Only on a phone that got the app from
 * Google Play, since only there is a listing to rate: a build from the Releases page never asks.
 */
@Composable
internal fun RatingPrompt() {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { asking = installedFromPlay(context) && ratingDueNow(context) }
    if (!asking) return
    val later = {
        asking = false
        postponeRating(context)
        AppLog.i("Rating", "Later")
    }
    AlertDialog(
        onDismissRequest = later,
        title = { Text(stringResource(R.string.rating_title)) },
        text = { Text(stringResource(R.string.rating_text)) },
        confirmButton = {
            TextButton(onClick = {
                asking = false
                ratingAnswered(context)
                AppLog.i("Rating", "Went to rate")
                context.openPlayListing()
            }) { Text(stringResource(R.string.rating_rate)) }
        },
        dismissButton = { TextButton(onClick = later) { Text(stringResource(R.string.rating_later)) } },
    )
}

private fun Context.openPlayListing() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()))
    } catch (e: ActivityNotFoundException) {
        // No Play app after all: the listing in the browser, if there is one.
        try {
            startActivity(Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()))
        } catch (e: ActivityNotFoundException) {
            AppLog.w("Rating", "Nothing on this phone opens the Play listing", e)
        }
    }
}
