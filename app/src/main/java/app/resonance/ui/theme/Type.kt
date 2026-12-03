package app.resonance.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Maven Pro is the Resonance wordmark face on the web; it carries the app's display type. */
val MavenPro = androidx.compose.ui.text.font.FontFamily.SansSerif

private val Default = Typography()

val ResonanceTypography = Default.copy(
    displayLarge = Default.displayLarge.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp
    ),
    displayMedium = Default.displayMedium.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.9).sp
    ),
    displaySmall = Default.displaySmall.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineLarge = Default.headlineLarge.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = Default.headlineMedium.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = Default.headlineSmall.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = Default.titleLarge.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = Default.titleMedium.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = Default.titleSmall.copy(
        fontFamily = MavenPro,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = Default.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = Default.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = Default.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = Default.labelLarge.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = Default.labelMedium.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = Default.labelSmall.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 1.1.sp
    )
)
