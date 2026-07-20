package com.example.recitationofwords.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppThemeColor(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val background: Color,
    val surface: Color,
    val onPrimary: Color,
    val onSecondary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val darkPrimary: Color,
    val darkSecondary: Color,
    val darkTertiary: Color,
    val darkBackground: Color,
    val darkSurface: Color,
    val darkOnPrimary: Color,
    val darkOnSecondary: Color,
    val darkOnBackground: Color,
    val darkOnSurface: Color,
    val darkSurfaceVariant: Color,
    val darkOnSurfaceVariant: Color,
    val label: String
) {
    CORAL(
        primary = Color(0xFFD85F3B),
        secondary = Color(0xFFE07A5F),
        tertiary = Color(0xFFF2A68D),
        background = Color(0xFFFAF6F0),
        surface = Color(0xFFFFFFFF),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = Color(0xFF332924),
        onSurface = Color(0xFF332924),
        surfaceVariant = Color(0xFFF4EDE2),
        onSurfaceVariant = Color(0xFF704A3A),

        darkPrimary = Color(0xFFF2A68D),
        darkSecondary = Color(0xFFE07A5F),
        darkTertiary = Color(0xFFB0563C),
        darkBackground = Color(0xFF1E1715),
        darkSurface = Color(0xFF2B201D),
        darkOnPrimary = Color(0xFF4A190C),
        darkOnSecondary = Color(0xFF4A190C),
        darkOnBackground = Color(0xFFF7ECE9),
        darkOnSurface = Color(0xFFF7ECE9),
        darkSurfaceVariant = Color(0xFF3A2B27),
        darkOnSurfaceVariant = Color(0xFFE5C8C0),
        label = "温暖珊瑚橙"
    ),
    BLUE(
        primary = Color(0xFF1976D2),
        secondary = Color(0xFF42A5F5),
        tertiary = Color(0xFF90CAF9),
        background = Color(0xFFF4F7FC),
        surface = Color(0xFFFFFFFF),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = Color(0xFF1A2635),
        onSurface = Color(0xFF1A2635),
        surfaceVariant = Color(0xFFE3EFFC),
        onSurfaceVariant = Color(0xFF15355A),

        darkPrimary = Color(0xFF90CAF9),
        darkSecondary = Color(0xFF42A5F5),
        darkTertiary = Color(0xFF1565C0),
        darkBackground = Color(0xFF0F151E),
        darkSurface = Color(0xFF1B2330),
        darkOnPrimary = Color(0xFF0B1728),
        darkOnSecondary = Color(0xFF0B1728),
        darkOnBackground = Color(0xFFE3EFFC),
        darkOnSurface = Color(0xFFE3EFFC),
        darkSurfaceVariant = Color(0xFF253346),
        darkOnSurfaceVariant = Color(0xFF90CAF9),
        label = "静谧晴空蓝"
    ),
    GREEN(
        primary = Color(0xFF00796B),
        secondary = Color(0xFF009688),
        tertiary = Color(0xFF80CBC4),
        background = Color(0xFFF3F8F7),
        surface = Color(0xFFFFFFFF),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = Color(0xFF1A2E2C),
        onSurface = Color(0xFF1A2E2C),
        surfaceVariant = Color(0xFFE0F2F1),
        onSurfaceVariant = Color(0xFF004D40),

        darkPrimary = Color(0xFF80CBC4),
        darkSecondary = Color(0xFF009688),
        darkTertiary = Color(0xFF004D40),
        darkBackground = Color(0xFF091412),
        darkSurface = Color(0xFF112220),
        darkOnPrimary = Color(0xFF041916),
        darkOnSecondary = Color(0xFF041916),
        darkOnBackground = Color(0xFFE0F2F1),
        darkOnSurface = Color(0xFFE0F2F1),
        darkSurfaceVariant = Color(0xFF162E2B),
        darkOnSurfaceVariant = Color(0xFF80CBC4),
        label = "森林复古绿"
    ),
    PINK(
        primary = Color(0xFFD81B60),
        secondary = Color(0xFFF06292),
        tertiary = Color(0xFFF48FB1),
        background = Color(0xFFFDF6F8),
        surface = Color(0xFFFFFFFF),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = Color(0xFF351A25),
        onSurface = Color(0xFF351A25),
        surfaceVariant = Color(0xFFFCE4EC),
        onSurfaceVariant = Color(0xFF880E4F),

        darkPrimary = Color(0xFFF48FB1),
        darkSecondary = Color(0xFFF06292),
        darkTertiary = Color(0xFF880E4F),
        darkBackground = Color(0xFF210F15),
        darkSurface = Color(0xFF301B22),
        darkOnPrimary = Color(0xFF2D0512),
        darkOnSecondary = Color(0xFF2D0512),
        darkOnBackground = Color(0xFFFCE4EC),
        darkOnSurface = Color(0xFFFCE4EC),
        darkSurfaceVariant = Color(0xFF452431),
        darkOnSurfaceVariant = Color(0xFFF48FB1),
        label = "浪漫蔷薇粉"
    ),
    PURPLE(
        primary = Color(0xFF8E24AA),
        secondary = Color(0xFFAB47BC),
        tertiary = Color(0xFFCE93D8),
        background = Color(0xFFF9F2FC),
        surface = Color(0xFFFFFFFF),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = Color(0xFF2C1A35),
        onSurface = Color(0xFF2C1A35),
        surfaceVariant = Color(0xFFF3E5F5),
        onSurfaceVariant = Color(0xFF4A148C),

        darkPrimary = Color(0xFFCE93D8),
        darkSecondary = Color(0xFFAB47BC),
        darkTertiary = Color(0xFF4A148C),
        darkBackground = Color(0xFF1A0F21),
        darkSurface = Color(0xFF271B30),
        darkOnPrimary = Color(0xFF21052D),
        darkOnSecondary = Color(0xFF21052D),
        darkOnBackground = Color(0xFFF3E5F5),
        darkOnSurface = Color(0xFFF3E5F5),
        darkSurfaceVariant = Color(0xFF392445),
        darkOnSurfaceVariant = Color(0xFFCE93D8),
        label = "优雅罗兰紫"
    );

    companion object {
        fun fromKey(key: String): AppThemeColor {
            return entries.firstOrNull { it.name.lowercase() == key.lowercase() } ?: CORAL
        }
    }
}

@Composable
fun RecitationOfWordsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeKey: String = "coral",
    content: @Composable () -> Unit,
) {
    val themeColor = AppThemeColor.fromKey(themeKey)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = themeColor.darkPrimary,
            secondary = themeColor.darkSecondary,
            tertiary = themeColor.darkTertiary,
            background = themeColor.darkBackground,
            surface = themeColor.darkSurface,
            onPrimary = themeColor.darkOnPrimary,
            onSecondary = themeColor.darkOnSecondary,
            onBackground = themeColor.darkOnBackground,
            onSurface = themeColor.darkOnSurface,
            surfaceVariant = themeColor.darkSurfaceVariant,
            onSurfaceVariant = themeColor.darkOnSurfaceVariant,
            primaryContainer = themeColor.darkSurfaceVariant,
            onPrimaryContainer = themeColor.darkPrimary,
            secondaryContainer = themeColor.darkSurfaceVariant,
            onSecondaryContainer = themeColor.darkSecondary,
            tertiaryContainer = themeColor.darkSurfaceVariant,
            onTertiaryContainer = themeColor.darkTertiary
        )
    } else {
        lightColorScheme(
            primary = themeColor.primary,
            secondary = themeColor.secondary,
            tertiary = themeColor.tertiary,
            background = themeColor.background,
            surface = themeColor.surface,
            onPrimary = themeColor.onPrimary,
            onSecondary = themeColor.onSecondary,
            onBackground = themeColor.onBackground,
            onSurface = themeColor.onSurface,
            surfaceVariant = themeColor.surfaceVariant,
            onSurfaceVariant = themeColor.onSurfaceVariant,
            primaryContainer = themeColor.surfaceVariant,
            onPrimaryContainer = themeColor.primary,
            secondaryContainer = themeColor.surfaceVariant,
            onSecondaryContainer = themeColor.secondary,
            tertiaryContainer = themeColor.surfaceVariant,
            onTertiaryContainer = themeColor.tertiary
        )
    }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
