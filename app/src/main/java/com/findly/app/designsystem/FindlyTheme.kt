package com.findly.app.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class FindlyThemeId(val displayName: String) {
    FIND_MY_BLUE("Find My Blue"),
    MIDNIGHT("Midnight"),
    OLED_BLACK("OLED Black"),
    SNOW("Snow"),
    EMERALD("Emerald"),
    GRAPHITE("Graphite"),
    OCEAN("Ocean"),
    LAVENDER("Lavender"),
    ROSE("Rose"),
    SUNSET("Sunset"),
    ARCTIC("Arctic"),
    AMETHYST("Amethyst"),
    CYBER("Cyber"),
    FOREST("Forest")
}

enum class AppearanceMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Immutable
data class FindlyPalette(
    val bg: Color,
    val bgSubtle: Color,
    val card: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val positive: Color,
    val positiveSoft: Color,
    val negative: Color,
    val negativeSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val isDark: Boolean
)

object FindlyThemeCatalog {
    fun paletteFor(themeId: FindlyThemeId, isDark: Boolean): FindlyPalette {
        return when (themeId) {
            FindlyThemeId.FIND_MY_BLUE -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFF4F7FB),
                    bgSubtle = Color(0xFFE8EEF7),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFD5DFEE),
                    textPrimary = Color(0xFF0F172A),
                    textSecondary = Color(0xFF475569),
                    accent = Color(0xFF0A84FF),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF16A34A),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFD97706),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF080D16),
                    bgSubtle = Color(0xFF101827),
                    card = Color(0xFF141E30),
                    border = Color(0xFF22314A),
                    textPrimary = Color(0xFFF8FAFC),
                    textSecondary = Color(0xFF94A3B8),
                    accent = Color(0xFF38BDF8),
                    accentText = Color(0xFF062033),
                    positive = Color(0xFF34D399),
                    negative = Color(0xFFF87171),
                    warning = Color(0xFFFBBF24),
                    isDark = true
                )
            }

            FindlyThemeId.MIDNIGHT -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFF2F5FA),
                    bgSubtle = Color(0xFFE6ECF5),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFD5DFEE),
                    textPrimary = Color(0xFF0F172A),
                    textSecondary = Color(0xFF475569),
                    accent = Color(0xFF1E3A8A),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF16A34A),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFD97706),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF090F1A),
                    bgSubtle = Color(0xFF111A2B),
                    card = Color(0xFF142034),
                    border = Color(0xFF22334F),
                    textPrimary = Color(0xFFF1F5F9),
                    textSecondary = Color(0xFF94A3B8),
                    accent = Color(0xFF60A5FA),
                    accentText = Color(0xFF082F49),
                    positive = Color(0xFF4ADE80),
                    negative = Color(0xFFFB7185),
                    warning = Color(0xFFFBBF24),
                    isDark = true
                )
            }

            FindlyThemeId.OLED_BLACK -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFFAFAFA),
                    bgSubtle = Color(0xFFF0F0F2),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFE4E4E7),
                    textPrimary = Color(0xFF09090B),
                    textSecondary = Color(0xFF52525B),
                    accent = Color(0xFF18181B),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF16A34A),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFD97706),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF000000),
                    bgSubtle = Color(0xFF0C0C0E),
                    card = Color(0xFF111114),
                    border = Color(0xFF242429),
                    textPrimary = Color(0xFFFFFFFF),
                    textSecondary = Color(0xFF9CA3AF),
                    accent = Color(0xFF38BDF8),
                    accentText = Color(0xFF082F49),
                    positive = Color(0xFF4ADE80),
                    negative = Color(0xFFF87171),
                    warning = Color(0xFFFACC15),
                    isDark = true
                )
            }

            FindlyThemeId.SNOW -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFFFFFFF),
                    bgSubtle = Color(0xFFF5F6F8),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFE5E7EB),
                    textPrimary = Color(0xFF111827),
                    textSecondary = Color(0xFF6B7280),
                    accent = Color(0xFF111827),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF16A34A),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFD97706),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF111214),
                    bgSubtle = Color(0xFF191B1F),
                    card = Color(0xFF1E2025),
                    border = Color(0xFF2C3038),
                    textPrimary = Color(0xFFF9FAFB),
                    textSecondary = Color(0xFF9CA3AF),
                    accent = Color(0xFFF3F4F6),
                    accentText = Color(0xFF111827),
                    positive = Color(0xFF34D399),
                    negative = Color(0xFFF87171),
                    warning = Color(0xFFFBBF24),
                    isDark = true
                )
            }

            FindlyThemeId.EMERALD -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFECFDF5),
                    bgSubtle = Color(0xFFD1FAE5),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFA7F3D0),
                    textPrimary = Color(0xFF064E3B),
                    textSecondary = Color(0xFF047857),
                    accent = Color(0xFF059669),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF059669),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFB45309),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF04150F),
                    bgSubtle = Color(0xFF082219),
                    card = Color(0xFF0B2B20),
                    border = Color(0xFF154534),
                    textPrimary = Color(0xFFECFDF5),
                    textSecondary = Color(0xFF6EE7B7),
                    accent = Color(0xFF10B981),
                    accentText = Color(0xFF022C22),
                    positive = Color(0xFF34D399),
                    negative = Color(0xFFFB7185),
                    warning = Color(0xFFFBBF24),
                    isDark = true
                )
            }

            FindlyThemeId.GRAPHITE -> if (!isDark) {
                buildPalette(
                    bg = Color(0xFFF4F4F5),
                    bgSubtle = Color(0xFFE4E4E7),
                    card = Color(0xFFFFFFFF),
                    border = Color(0xFFD4D4D8),
                    textPrimary = Color(0xFF18181B),
                    textSecondary = Color(0xFF52525B),
                    accent = Color(0xFF3F3F46),
                    accentText = Color(0xFFFFFFFF),
                    positive = Color(0xFF16A34A),
                    negative = Color(0xFFDC2626),
                    warning = Color(0xFFD97706),
                    isDark = false
                )
            } else {
                buildPalette(
                    bg = Color(0xFF121214),
                    bgSubtle = Color(0xFF1C1C20),
                    card = Color(0xFF222226),
                    border = Color(0xFF34343B),
                    textPrimary = Color(0xFFFAFAFA),
                    textSecondary = Color(0xFFA1A1AA),
                    accent = Color(0xFFD4D4D8),
                    accentText = Color(0xFF18181B),
                    positive = Color(0xFF4ADE80),
                    negative = Color(0xFFF87171),
                    warning = Color(0xFFFBBF24),
                    isDark = true
                )
            }

            FindlyThemeId.OCEAN -> if (!isDark) {
                buildPalette(Color(0xFFF0F9FF), Color(0xFFE0F2FE), Color(0xFFFFFFFF), Color(0xFFBAE6FD), Color(0xFF0C4A6E), Color(0xFF0369A1), Color(0xFF0284C7), Color(0xFFFFFFFF), Color(0xFF059669), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF06141B), Color(0xFF0B202B), Color(0xFF0F2936), Color(0xFF1A3D4F), Color(0xFFF0F9FF), Color(0xFF7DD3FC), Color(0xFF22D3EE), Color(0xFF083344), Color(0xFF34D399), Color(0xFFFB7185), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.LAVENDER -> if (!isDark) {
                buildPalette(Color(0xFFF7F5FF), Color(0xFFEDE9FE), Color(0xFFFFFFFF), Color(0xFFDDD6FE), Color(0xFF2E1065), Color(0xFF6D28D9), Color(0xFF7C3AED), Color(0xFFFFFFFF), Color(0xFF16A34A), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF13101E), Color(0xFF1C172B), Color(0xFF221C33), Color(0xFF352D4D), Color(0xFFF5F3FF), Color(0xFFC4B5FD), Color(0xFFA78BFA), Color(0xFF1E1B4B), Color(0xFF4ADE80), Color(0xFFFB7185), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.ROSE -> if (!isDark) {
                buildPalette(Color(0xFFFFF5F7), Color(0xFFFFE4E9), Color(0xFFFFFFFF), Color(0xFFFECDD3), Color(0xFF4C0519), Color(0xFF9F1239), Color(0xFFE11D48), Color(0xFFFFFFFF), Color(0xFF16A34A), Color(0xFFBE123C), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF1A0B10), Color(0xFF261118), Color(0xFF2E161E), Color(0xFF4A2330), Color(0xFFFFF1F2), Color(0xFFFDA4AF), Color(0xFFFB7185), Color(0xFF4C0519), Color(0xFF4ADE80), Color(0xFFFB7185), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.SUNSET -> if (!isDark) {
                buildPalette(Color(0xFFFFF7ED), Color(0xFFFFEDD5), Color(0xFFFFFFFF), Color(0xFFFED7AA), Color(0xFF431407), Color(0xFF9A3412), Color(0xFFEA580C), Color(0xFFFFFFFF), Color(0xFF16A34A), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF1A0E08), Color(0xFF26160E), Color(0xFF2E1C12), Color(0xFF4A2D1E), Color(0xFFFFF7ED), Color(0xFFFDBA74), Color(0xFFFB923C), Color(0xFF431407), Color(0xFF4ADE80), Color(0xFFF87171), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.ARCTIC -> if (!isDark) {
                buildPalette(Color(0xFFF0FDFA), Color(0xFFCCFBF1), Color(0xFFFFFFFF), Color(0xFF99F6E4), Color(0xFF134E4A), Color(0xFF0F766E), Color(0xFF0D9488), Color(0xFFFFFFFF), Color(0xFF059669), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF061517), Color(0xFF0C2225), Color(0xFF112B2F), Color(0xFF1E454A), Color(0xFFF0FDFA), Color(0xFF5EEAD4), Color(0xFF2DD4BF), Color(0xFF042F2E), Color(0xFF34D399), Color(0xFFFB7185), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.AMETHYST -> if (!isDark) {
                buildPalette(Color(0xFFFAF5FF), Color(0xFFF3E8FF), Color(0xFFFFFFFF), Color(0xFFE9D5FF), Color(0xFF3B0764), Color(0xFF6B21A8), Color(0xFF9333EA), Color(0xFFFFFFFF), Color(0xFF16A34A), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF140A1E), Color(0xFF1F102E), Color(0xFF261538), Color(0xFF3D2359), Color(0xFFFAF5FF), Color(0xFFD8B4FE), Color(0xFFC084FC), Color(0xFF3B0764), Color(0xFF4ADE80), Color(0xFFFB7185), Color(0xFFFBBF24), true)
            }

            FindlyThemeId.CYBER -> if (!isDark) {
                buildPalette(Color(0xFFF3F4F6), Color(0xFFE5E7EB), Color(0xFFFFFFFF), Color(0xFFD1D5DB), Color(0xFF09090B), Color(0xFF4B5563), Color(0xFF0EA5E9), Color(0xFFFFFFFF), Color(0xFF10B981), Color(0xFFEF4444), Color(0xFFF59E0B), false)
            } else {
                buildPalette(Color(0xFF070B12), Color(0xFF0F1724), Color(0xFF141F30), Color(0xFF22354F), Color(0xFFF0FDFA), Color(0xFF7DD3FC), Color(0xFF06B6D4), Color(0xFF083344), Color(0xFF22C55E), Color(0xFFFB7185), Color(0xFFFACC15), true)
            }

            FindlyThemeId.FOREST -> if (!isDark) {
                buildPalette(Color(0xFFF2F7F4), Color(0xFFE4EFE8), Color(0xFFFFFFFF), Color(0xFFCDE0D4), Color(0xFF143322), Color(0xFF4A6B58), Color(0xFF15803D), Color(0xFFFFFFFF), Color(0xFF16A34A), Color(0xFFDC2626), Color(0xFFD97706), false)
            } else {
                buildPalette(Color(0xFF0A160F), Color(0xFF112218), Color(0xFF162B1F), Color(0xFF254231), Color(0xFFECFDF5), Color(0xFF86EFAC), Color(0xFF22C55E), Color(0xFF052E16), Color(0xFF4ADE80), Color(0xFFF87171), Color(0xFFFBBF24), true)
            }
        }
    }

    private fun buildPalette(
        bg: Color,
        bgSubtle: Color,
        card: Color,
        border: Color,
        textPrimary: Color,
        textSecondary: Color,
        accent: Color,
        accentText: Color,
        positive: Color,
        negative: Color,
        warning: Color,
        isDark: Boolean
    ): FindlyPalette {
        val softAlpha = if (isDark) 0.20f else 0.12f
        return FindlyPalette(
            bg = bg,
            bgSubtle = bgSubtle,
            card = card,
            border = border,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textMuted = textSecondary.copy(alpha = 0.72f),
            accent = accent,
            accentText = accentText,
            accentSoft = accent.copy(alpha = softAlpha),
            positive = positive,
            positiveSoft = positive.copy(alpha = softAlpha),
            negative = negative,
            negativeSoft = negative.copy(alpha = softAlpha),
            warning = warning,
            warningSoft = warning.copy(alpha = softAlpha),
            isDark = isDark
        )
    }
}

val LocalFindlyPalette = staticCompositionLocalOf {
    FindlyThemeCatalog.paletteFor(FindlyThemeId.FIND_MY_BLUE, isDark = false)
}

@Composable
fun FindlyTheme(
    themeId: FindlyThemeId = FindlyThemeId.FIND_MY_BLUE,
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val palette = FindlyThemeCatalog.paletteFor(themeId, useDark)

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentText,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgSubtle,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.negative
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentText,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgSubtle,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.negative
        )
    }

    CompositionLocalProvider(
        LocalFindlyPalette provides palette,
        LocalFindlyFontScale provides fontScale
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = createFindlyTypography(fontScale),
            content = content
        )
    }
}
