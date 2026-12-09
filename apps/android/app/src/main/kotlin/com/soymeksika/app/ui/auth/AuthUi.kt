package com.soymeksika.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.ui.theme.LocalSoyColors

/** Public pages the app links to. */
internal object SoyLinks {
    const val PRIVACY = "https://soymeksika.com/privacidad"
    const val HELP = "mailto:hola@soymeksika.com"
}

/** "5512345678" → "55 1234 5678" (Mexican 2-4-4 grouping; partial input is grouped as typed). */
internal fun groupMxDigits(digits: String): String = buildString {
    digits.forEachIndexed { i, c ->
        if (i == 2 || i == 6) append(' ')
        append(c)
    }
}

/** "5512345678" → "+52 55 1234 5678". */
internal fun formatMxPhone(digits: String): String = "+52 " + groupMxDigits(digits)

/** Shows the raw digits of the phone field grouped as "55 1234 5678". */
internal object MxPhoneVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val grouped = groupMxDigits(raw)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val shifted = when {
                    offset <= 2 -> offset
                    offset <= 6 -> offset + 1
                    else -> offset + 2
                }
                return shifted.coerceIn(0, grouped.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val shifted = when {
                    offset <= 2 -> offset
                    offset <= 7 -> offset - 1
                    else -> offset - 2
                }
                return shifted.coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(grouped), mapping)
    }
}

/** Big bold screen title ("¿Cuál es tu número?"). */
@Composable
internal fun AuthHeadline(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.6).sp),
        color = LocalSoyColors.current.text,
    )
}

/** Small label above a field ("Celular", "Apodo público"). */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.labelMedium, color = LocalSoyColors.current.textSoft)
}

/**
 * Outlined field colors on the dark palette. [accent] forces the border color in both
 * focused and unfocused states (green when a nickname is available, for example).
 */
@Composable
internal fun soyFieldColors(accent: Color? = null): TextFieldColors {
    val colors = LocalSoyColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        disabledTextColor = colors.muted,
        errorTextColor = colors.text,
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface,
        disabledContainerColor = colors.surface,
        errorContainerColor = colors.surface,
        cursorColor = colors.rosa,
        errorCursorColor = colors.danger,
        focusedBorderColor = accent ?: colors.rosa,
        unfocusedBorderColor = accent ?: colors.locked,
        disabledBorderColor = colors.locked,
        errorBorderColor = colors.danger,
        focusedPlaceholderColor = colors.muted,
        unfocusedPlaceholderColor = colors.muted,
        focusedTrailingIconColor = colors.textSoft,
        unfocusedTrailingIconColor = colors.textSoft,
    )
}

internal val FieldShape = RoundedCornerShape(14.dp)

/** Surface note with a gold icon, like the privacy reassurance under the phone field. */
@Composable
internal fun InfoNote(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.surface, FieldShape)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp), color = colors.textSoft)
    }
}

/** A clickable or URL span inside a sentence. */
internal sealed interface InlineLink {
    val text: String

    data class Action(override val text: String, val onClick: () -> Unit) : InlineLink

    data class Url(override val text: String, val url: String) : InlineLink
}

/**
 * Turns [full] (already formatted, e.g. "Acepto las Reglas del juego y el Aviso de privacidad.")
 * into an annotated string where each [links] text is a pink, underlined link.
 */
@Composable
internal fun rememberLinkedText(full: String, links: List<InlineLink>, boldParts: List<String> = emptyList()): AnnotatedString {
    val colors = LocalSoyColors.current
    return remember(full, links, boldParts, colors) {
        val styles = TextLinkStyles(SpanStyle(color = colors.rosaLight, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))
        buildAnnotatedString {
            append(full)
            boldParts.forEach { part ->
                val start = full.indexOf(part)
                if (start >= 0) addStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.Bold), start, start + part.length)
            }
            links.forEach { link ->
                val start = full.indexOf(link.text)
                if (start < 0) return@forEach
                val end = start + link.text.length
                when (link) {
                    is InlineLink.Action -> addLink(LinkAnnotation.Clickable(link.text, styles) { link.onClick() }, start, end)
                    is InlineLink.Url -> addLink(LinkAnnotation.Url(link.url, styles), start, end)
                }
            }
        }
    }
}
