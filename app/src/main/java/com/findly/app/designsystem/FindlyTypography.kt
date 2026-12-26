package com.findly.app.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.findly.app.R

val FindlySansFontFamily = FontFamily(
    Font(resId = R.font.sf_pro_rounded_regular, weight = FontWeight.Normal),
    Font(resId = R.font.sf_pro_rounded_medium, weight = FontWeight.Medium),
    Font(resId = R.font.sf_pro_rounded_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.sf_pro_rounded_bold, weight = FontWeight.Bold)
)

val FindlyMonoFontFamily = FontFamily(
    Font(resId = R.font.dm_mono, weight = FontWeight.Normal)
)

val LocalFindlyFontScale = staticCompositionLocalOf { 1.0f }

fun createFindlyTypography(scale: Float = 1.0f): Typography {
    fun s(spVal: Float) = (spVal * scale.coerceIn(0.85f, 1.25f)).sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(36f),
            lineHeight = s(42f),
            letterSpacing = (-0.5).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(28f),
            lineHeight = s(34f),
            letterSpacing = (-0.3).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = s(30f)
        ),
        titleLarge = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = s(26f)
        ),
        titleMedium = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(16f),
            lineHeight = s(22f)
        ),
        titleSmall = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(15f),
            lineHeight = s(20f)
        ),
        bodyLarge = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(15f),
            lineHeight = s(21f)
        ),
        bodyMedium = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(14f),
            lineHeight = s(20f)
        ),
        bodySmall = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(12f),
            lineHeight = s(17f)
        ),
        labelLarge = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(14f),
            lineHeight = s(18f)
        ),
        labelMedium = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(12f),
            lineHeight = s(16f)
        ),
        labelSmall = TextStyle(
            fontFamily = FindlySansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(11f),
            lineHeight = s(14f),
            letterSpacing = 0.8.sp
        )
    )
}
