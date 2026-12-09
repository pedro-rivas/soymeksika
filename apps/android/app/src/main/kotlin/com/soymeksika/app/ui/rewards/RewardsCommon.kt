package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.soymeksika.app.ui.theme.LocalSoyColors
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

/** Live event shown by the Ranking tab when no event id is given and the home state has none. */
internal const val LIVE_EVENT_FALLBACK_ID = "reto-navideno"

private val EsMx: Locale = Locale.forLanguageTag("es-MX")

/** 1284 -> "1,284" (es-MX grouping). */
internal fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(EsMx).format(value.toLong())

private val EndDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", EsMx)

/** "30 de octubre de 2026". */
internal fun Instant.formatEndDate(): String = EndDateFormatter.format(atZone(ZoneId.systemDefault()))

/** Like runCatching, but never swallows coroutine cancellation. */
internal inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** Crown from the design (filled, 24 x 24). Tinted by the Icon that shows it. */
internal val CrownIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Crown", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 8f)
            lineToRelative(4.5f, 3.5f)
            lineTo(12f, 5f)
            lineToRelative(4.5f, 6.5f)
            lineTo(21f, 8f)
            lineToRelative(-2f, 11f)
            horizontalLineTo(5f)
            close()
        }
        .build()
}

/** Shield with a check mark (stroked), used in the anti-fraud review note. */
internal val ShieldCheckIcon: ImageVector by lazy {
    ImageVector.Builder(name = "ShieldCheck", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3f)
            lineToRelative(8f, 4f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 5f, -3.5f, 8f, -8f, 9f)
            curveToRelative(-4.5f, -1f, -8f, -4f, -8f, -9f)
            verticalLineTo(7f)
            close()
            moveTo(9f, 12f)
            lineToRelative(2f, 2f)
            lineToRelative(4f, -4f)
        }
        .build()
}

/** 44 dp icon button on a dark surface (48 dp touch target from Material). */
@Composable
internal fun SurfaceIconButton(
    icon: ImageVector,
    contentDescription: String,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = shape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.surface, contentColor = colors.text),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}
