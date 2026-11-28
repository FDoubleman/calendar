package app.wannianli.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Medium),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelSmall = TextStyle(fontSize = 11.sp),
)

private val LightScheme = lightColorScheme(
    primary = AppColor.Primary,
    onPrimary = Color.White,
    primaryContainer = AppColor.WarmCardBg,
    onPrimaryContainer = AppColor.TextPrimary,
    secondary = AppColor.Accent,
    onSecondary = Color.White,
    background = AppColor.PageBg,
    onBackground = AppColor.TextPrimary,
    surface = AppColor.CardBg,
    onSurface = AppColor.TextPrimary,
    surfaceVariant = AppColor.WarmCardBg,
    onSurfaceVariant = AppColor.TextSecondary,
    outline = AppColor.Divider,
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFB5433C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A2019),
    onPrimaryContainer = Color(0xFFE9E9E9),
    secondary = Color(0xFFE4554B),
    onSecondary = Color.White,
    background = Color(0xFF121212),
    onBackground = Color(0xFFE9E9E9),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFE9E9E9),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFA0A0A0),
    outline = Color(0xFF3A3A3A),
)

/**
 * 应用主题。
 *
 * 官方四个页面主体为浅色（深色模式下也只是局部换色），因此这里固定浅色主题，
 * 但保留状态栏沉浸式处理（见 MainActivity）。
 */
@Composable
fun WanNianLiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // 把深色标记写进 token 对象；读取颜色的 Composable 会自动重组
    AppColor.isDark = darkTheme
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = AppTypography,
        content = content,
    )
}
