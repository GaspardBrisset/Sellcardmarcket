package com.gaspard.pokescan.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Locale

private val Scheme = lightColorScheme(
    primary = Color(0xFFD32F2F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFF1E3A8A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE3FF),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFFF6F7FB),
    surface = Color.White,
)

@Composable
fun PokeScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}

fun euro(v: Double?): String = if (v == null) "—" else String.format(Locale.FRANCE, "%.2f €", v)

fun parsePrice(s: String): Double? = s.trim().replace(',', '.').replace("€", "").trim().toDoubleOrNull()

val CONDITIONS = listOf("MT", "NM", "EX", "GD", "LP", "PL", "PO")
