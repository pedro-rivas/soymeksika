package com.soymeksika.app.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The bottom bar's outline icons, traced from the design's 24x24 SVGs (2 px round strokes). */
internal object NavIcons {
    val Home: ImageVector = outline("home", "M3 11l9-7 9 7v9a1 1 0 01-1 1h-5v-6H9v6H4a1 1 0 01-1-1z")
    val Ranking: ImageVector = outline("ranking", "M8 21V11M16 21V7M12 21V3M4 21h16")
    val Profile: ImageVector = outline("profile", "M12 4a4 4 0 1 1 0 8a4 4 0 1 1 0-8z", "M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6")

    private fun outline(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.forEach { d ->
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
