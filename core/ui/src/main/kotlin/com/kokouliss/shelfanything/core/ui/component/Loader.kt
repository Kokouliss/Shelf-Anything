package com.kokouliss.shelfanything.core.ui.component

import androidx.compose.animation.core.EaseOutBack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import com.kokouliss.shelfanything.core.ui.R
import com.kokouliss.shelfanything.core.ui.theme.Motion
import com.kokouliss.shelfanything.core.ui.theme.rememberEndlessMillis
import com.kokouliss.shelfanything.core.ui.theme.rememberReducedMotion

// One loop, in parts of 1: the three pieces land on the shelf one after the other, rest there, then fade together.
private const val STEP = 0.14f
private const val ARRIVE = 0.3f
private const val LEAVE_AT = 0.84f
private const val LEAVE = 0.12f

/** How far above the shelf a piece starts, in units of the logo's 100-unit box: outside the tile, so it drops in. */
private const val FROM_ABOVE = 70f

/** The pieces of the logo, in the order they are drawn: circle, square, triangle. */
internal const val PIECES = 3

/** A moment of the loop with everything in place: what a phone with animations off shows. */
internal const val LOADER_AT_REST = 0.75f

/** How far piece [index] has come at [t] of the loop: 0 not yet there, 1 standing on the shelf. */
internal fun arrival(t: Float, index: Int): Float = ((t - index * STEP) / ARRIVE).coerceIn(0f, 1f)

/** How far the pieces have faded at the end of the loop. */
internal fun leaving(t: Float): Float = ((t - LEAVE_AT) / LEAVE).coerceIn(0f, 1f)

/**
 * The app logo on its tile while something loads. The shelf never moves; the three pieces of the
 * logo drop onto it from above, one after the other from the left, land with a little give, and
 * fade to come again. Its last frame before the fade is the app icon. One loop is
 * [Motion.LOADER_LOOP]. Decoration: the caller says "Loading".
 */
@Composable
fun AppLoader(modifier: Modifier = Modifier) {
    val logo = ImageVector.vectorResource(R.drawable.core_ui_logo_shelf)
    // The art of the logo itself, so nothing is drawn a second time: the shelf, then the three pieces.
    val group = logo.root.first() as VectorGroup
    val parts = remember(logo) {
        group.map { it as VectorPath }.map { PathParser().addPathNodes(it.pathData).toPath() to checkNotNull(it.fill) }
    }
    val still = rememberReducedMotion()
    val millis = rememberEndlessMillis(moving = !still)
    Canvas(modifier.clip(LogoTileShape).background(LogoTile)) {
        val t = if (still) LOADER_AT_REST else millis.longValue % Motion.LOADER_LOOP / Motion.LOADER_LOOP.toFloat()
        withTransform({
            scale(size.width / logo.viewportWidth, size.height / logo.viewportHeight, Offset.Zero)
            translate(group.translationX, group.translationY)
            scale(group.scaleX, group.scaleY, Offset.Zero)
        }) {
            val (shelf, white) = parts.first()
            drawPath(shelf, white)
            val alpha = 1f - leaving(t)
            parts.drop(1).forEachIndexed { index, (piece, fill) ->
                // Past 1 for a moment: the piece lands a little low, then settles on the shelf.
                val away = 1f - EaseOutBack.transform(arrival(t, index))
                translate(top = -FROM_ABOVE * away) { drawPath(piece, fill, alpha = alpha) }
            }
        }
    }
}
