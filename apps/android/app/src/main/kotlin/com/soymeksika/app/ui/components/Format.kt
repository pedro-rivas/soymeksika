package com.soymeksika.app.ui.components

import java.text.NumberFormat
import java.util.Locale

private val EsMx: Locale = Locale.forLanguageTag("es-MX")

/** 1284 -> "1,284" (es-MX grouping). Every score, total and count on screen goes through this. */
fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(EsMx).format(value.toLong())
