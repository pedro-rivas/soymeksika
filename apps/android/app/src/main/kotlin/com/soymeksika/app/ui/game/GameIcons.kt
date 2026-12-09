package com.soymeksika.app.ui.game

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Line icons from the round mockups (24 x 24, stroked). The bundled Material icon set
 * (material-icons-core) does not have them. Icon() tints them.
 */
internal object GameIcons {
    private const val CIRCLE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0 -18z"
    private const val SCREEN = "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3H6a3 3 0 0 1 -3 -3V8a3 3 0 0 1 3 -3z"

    val ArrowUp by lazy { icon("ArrowUp", 2.4f, "M12 19V5M5 12l7 -7 7 7") }
    val Clock by lazy { icon("Clock", 2f, CIRCLE, "M12 7v5l3 2") }
    val Info by lazy { icon("Info", 2f, CIRCLE, "M12 8v5M12 16v0.01") }
    val Video by lazy { icon("Video", 2f, SCREEN, fill = "M10 9.5v5l4.5 -2.5z") }
    val VideoOff by lazy { icon("VideoOff", 1.8f, SCREEN, "M3 3l18 18") }
    val Shield by lazy { icon("Shield", 1.8f, "M12 3l8 4v5c0 5 -3.5 8 -8 9c-4.5 -1 -8 -4 -8 -9V7z", "M12 8v5M12 16v0.01") }
    val WifiOff by lazy {
        icon(
            "WifiOff",
            1.8f,
            "M2 8.5a15 15 0 0 1 20 0M5 12a10 10 0 0 1 14 0M8.5 15.5a5 5 0 0 1 7 0M12 19h0.01M3 3l18 18",
        )
    }
    val Retry by lazy { icon("Retry", 2.2f, "M21 12a9 9 0 1 1 -3 -6.7", "M21 4v5h-5") }
    val Gift by lazy {
        icon(
            "Gift",
            2f,
            "M20 12v9H4v-9M2 7h20v5H2zM12 21V7",
            "M12 7H8a2.5 2.5 0 1 1 0 -5c3 0 4 5 4 5zM12 7h4a2.5 2.5 0 0 0 0 -5c-3 0 -4 5 -4 5z",
        )
    }

    private fun icon(name: String, strokeWidth: Float, vararg strokes: String, fill: String? = null): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in strokes) {
            builder.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        if (fill != null) builder.addPath(pathData = addPathNodes(fill), fill = SolidColor(Color.Black))
        return builder.build()
    }
}
