@file:OptIn(ExperimentalTextApi::class)

package ru.astra.remote.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.astra.remote.R

// Brandbook palette
object Brand {
    val Graphite = Color(0xFF141414)
    val Dark = Color(0xFF1E1E1E)
    val Surface = Color(0xFF262626)
    val Line = Color(0xFF343432)
    val Bone = Color(0xFFECECE6)
    val Grey = Color(0xFF9A9A92)
    val GreyDim = Color(0xFF6B6B64)
    val Accent = Color(0xFF95B700)
    val AccentLight = Color(0xFFB3D400)
    val AccentDeep = Color(0xFF3A4600)
    val AccentInk = Color(0xFF2A3300)
    val Red = Color(0xFFD6453A)
}

private fun unbounded(weight: Int) = Font(
    R.font.unbounded, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private fun onest(weight: Int) = Font(
    R.font.onest, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Unbounded = FontFamily(unbounded(500), unbounded(600), unbounded(700))
val Onest = FontFamily(onest(400), onest(500), onest(600))

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 56.sp, lineHeight = 60.sp),
    displayMedium = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 40.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 18.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 16.sp, lineHeight = 22.sp),
    titleMedium = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight(600), fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight(400), fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight(600), fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight(500), fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight(500), fontSize = 11.sp, lineHeight = 14.sp),
)

private val colors = darkColorScheme(
    primary = Brand.Accent,
    onPrimary = Brand.Graphite,
    primaryContainer = Brand.AccentDeep,
    onPrimaryContainer = Brand.AccentLight,
    secondary = Brand.AccentLight,
    onSecondary = Brand.Graphite,
    tertiary = Brand.AccentLight,
    background = Brand.Graphite,
    onBackground = Brand.Bone,
    surface = Brand.Graphite,
    onSurface = Brand.Bone,
    surfaceVariant = Brand.Dark,
    onSurfaceVariant = Brand.Grey,
    surfaceContainerLowest = Brand.Graphite,
    surfaceContainerLow = Brand.Dark,
    surfaceContainer = Brand.Dark,
    surfaceContainerHigh = Brand.Surface,
    surfaceContainerHighest = Brand.Line,
    outline = Brand.Line,
    outlineVariant = Brand.Line,
    error = Brand.Red,
    onError = Brand.Bone,
    inverseSurface = Brand.Bone,
    inverseOnSurface = Brand.Graphite,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun AstraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
