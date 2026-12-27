package app.lexiflow.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TidePalette(
    val id: String,
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgRail: Color,
    val bgCard: Color,
    val bgWell: Color,
    val bgSubtle: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val success: Color,
    val successSoft: Color,
    val archWallOuter: Color,
    val archWallInner: Color,
    val archSunBeam: Color
)

fun tidePaletteFor(theme: String): TidePalette = when (theme) {
    "dark" -> TidePalette(
        id = "dark", isDark = true,
        bgCanvas = Color(0xFF172027),
        bgRail = Color(0xFF1C2730),
        bgCard = Color(0xFF212E38),
        bgWell = Color(0xFF1A252E),
        bgSubtle = Color(0xFF283743),
        border = Color(0xFF344655),
        textPrimary = Color(0xFFF4EFE8),
        textSecondary = Color(0xFFA7B8C6),
        accent = Color(0xFF88A4B8),
        accentDeep = Color(0xFFA8C2D4),
        accentSoft = Color(0xFF293B49),
        warn = Color(0xFFD99B43),
        warnSoft = Color(0xFF3A2F1E),
        success = Color(0xFF66B2A0),
        successSoft = Color(0xFF1E3732),
        archWallOuter = Color(0xFF30404D),
        archWallInner = Color(0xFF212D37),
        archSunBeam = Color(0x28F4EFE8)
    )
    "forest" -> TidePalette(
        id = "forest", isDark = false,
        bgCanvas = Color(0xFFF2F3EE),
        bgRail = Color(0xFFE7EAE2),
        bgCard = Color(0xFFFAFBF8),
        bgWell = Color(0xFFEBEEE6),
        bgSubtle = Color(0xFFE2E6DC),
        border = Color(0xFFD0D7C9),
        textPrimary = Color(0xFF33473C),
        textSecondary = Color(0xFF5B6F63),
        accent = Color(0xFF5C7C6D),
        accentDeep = Color(0xFF365043),
        accentSoft = Color(0xFFDDE7E1),
        warn = Color(0xFFC48A3A),
        warnSoft = Color(0xFFF5EAD7),
        success = Color(0xFF437A67),
        successSoft = Color(0xFFDFEFE8),
        archWallOuter = Color(0xFFDFDCD0),
        archWallInner = Color(0xFFEDECE3),
        archSunBeam = Color(0x45FFFFFF)
    )
    "parchment" -> TidePalette(
        id = "parchment", isDark = false,
        bgCanvas = Color(0xFFF4EFE6),
        bgRail = Color(0xFFEADFCC),
        bgCard = Color(0xFFFCF9F3),
        bgWell = Color(0xFFEEE5D5),
        bgSubtle = Color(0xFFE6D8C5),
        border = Color(0xFFD7C4AD),
        textPrimary = Color(0xFF465B6B),
        textSecondary = Color(0xFF6B7D8C),
        accent = Color(0xFFC48A3A),
        accentDeep = Color(0xFF8C5D1E),
        accentSoft = Color(0xFFF4E6D0),
        warn = Color(0xFFB85D3B),
        warnSoft = Color(0xFFF6E3DC),
        success = Color(0xFF467A6E),
        successSoft = Color(0xFFE1EFEA),
        archWallOuter = Color(0xFFE5D4BE),
        archWallInner = Color(0xFFF3E9DA),
        archSunBeam = Color(0x55FFFFFF)
    )
    else -> TidePalette(
        id = "default", isDark = false,
        bgCanvas = Color(0xFFF4EFE8),
        bgRail = Color(0xFFEBE2D6),
        bgCard = Color(0xFFFAF7F2),
        bgWell = Color(0xFFEFE7DC),
        bgSubtle = Color(0xFFE7D8C9),
        border = Color(0xFFDDD0C0),
        textPrimary = Color(0xFF465B6B),
        textSecondary = Color(0xFF6B7D8C),
        accent = Color(0xFF7C96A8),
        accentDeep = Color(0xFF465B6B),
        accentSoft = Color(0xFFE2E9EE),
        warn = Color(0xFFC48A3A),
        warnSoft = Color(0xFFF5E9D6),
        success = Color(0xFF467A6E),
        successSoft = Color(0xFFE1EFEA),
        archWallOuter = Color(0xFFE6D7C6),
        archWallInner = Color(0xFFF4EDE4),
        archSunBeam = Color(0x60FFFFFF)
    )
}

val LocalTidePalette = staticCompositionLocalOf { tidePaletteFor("default") }

fun TidePalette.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF141D24),
        primaryContainer = accentSoft,
        onPrimaryContainer = textPrimary,
        secondary = accentDeep,
        onSecondary = Color(0xFF141D24),
        background = bgCanvas,
        onBackground = textPrimary,
        surface = bgCard,
        onSurface = textPrimary,
        surfaceVariant = bgSubtle,
        onSurfaceVariant = textSecondary,
        outline = border,
        error = warn
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = bgSubtle,
        onPrimaryContainer = textPrimary,
        secondary = accentDeep,
        onSecondary = Color.White,
        background = bgCanvas,
        onBackground = textPrimary,
        surface = bgCard,
        onSurface = textPrimary,
        surfaceVariant = bgSubtle,
        onSurfaceVariant = textSecondary,
        outline = border,
        error = warn
    )
}

@Composable
fun ProvideTideTheme(theme: String, content: @Composable () -> Unit) {
    val pal = tidePaletteFor(theme)
    CompositionLocalProvider(LocalTidePalette provides pal) {
        MaterialTheme(colorScheme = pal.toMaterialColorScheme(), content = content)
    }
}

/**
 * Architectural Travertine Card with soft slate shadow & hairline sandstone border.
 */
@Composable
fun TravertineCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    fill: Color? = null,
    borderColor: Color? = null,
    elevation: Dp = 2.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalTidePalette.current
    Surface(
        modifier = modifier.shadow(
            elevation = if (p.isDark) 0.dp else elevation,
            shape = RoundedCornerShape(radius),
            ambientColor = Color(0x1F465B6B),
            spotColor = Color(0x18465B6B)
        ),
        color = fill ?: p.bgCard,
        shape = RoundedCornerShape(radius),
        border = BorderStroke(1.dp, borderColor ?: p.border)
    ) {
        Column(content = content)
    }
}

/**
 * Signature #10 Nordic Architectural Archway & 4-Step Tide Water Gauge.
 */
@Composable
fun ArchTideGaugeCanvas(
    tidePercent: Int,
    modifier: Modifier = Modifier
) {
    val p = LocalTidePalette.current
    val target = (tidePercent.coerceIn(0, 100)) / 100f
    val animLevel by animateFloatAsState(targetValue = target, animationSpec = tween(550))
    val isEbb = tidePercent < 35
    val waterMain = if (isEbb) p.warn else p.accent
    val waterDeep = if (isEbb) Color(0xFF9C6923) else Color(0xFF566E80)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.22f, w * 0.22f)

        // Rounded outer sandstone facade matching #10 icon silhouette
        val framePath = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, corner))
        }
        clipPath(framePath) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(p.archWallOuter, p.archWallOuter.copy(alpha = 0.9f)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            // Subtle architectural diagonal shadow across outer wall
            val sunShadow = Path().apply {
                moveTo(0f, 0f); lineTo(w * 0.62f, 0f); lineTo(0f, h * 0.56f); close()
            }
            drawPath(sunShadow, color = Color(0x12000000))

            // Semicircular archway alcove geometry
            val archLeft = w * 0.24f
            val archRight = w * 0.76f
            val archW = archRight - archLeft
            val archRadius = archW / 2f
            val archTopY = h * 0.20f
            val springY = archTopY + archRadius
            val floorY = h * 0.80f

            val archPath = Path().apply {
                moveTo(archLeft, floorY)
                lineTo(archLeft, springY)
                arcTo(
                    rect = Rect(archLeft, archTopY, archRight, archTopY + archW),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                lineTo(archRight, floorY)
                close()
            }

            // Inner wall recess bevel
            drawPath(archPath, color = p.archWallInner)
            clipPath(archPath) {
                // Soft angled daylight beam inside archway
                val beam = Path().apply {
                    moveTo(archLeft + archW * 0.1f, archTopY)
                    lineTo(archRight, archTopY)
                    lineTo(archRight, floorY)
                    lineTo(archLeft, floorY * 0.86f)
                    close()
                }
                drawPath(beam, color = p.archSunBeam)

                // 4 Architectural Tide Steps
                val stepBaseY = floorY
                val stepTotalH = h * 0.26f
                val stepH = stepTotalH / 4f
                for (i in 0 until 4) {
                    val topY = stepBaseY - stepH * (4 - i)
                    val inset = (3 - i) * w * 0.025f
                    val stepActive = animLevel >= (0.20f + (3 - i) * 0.20f)
                    val stepColor = when {
                        stepActive && i == 0 -> waterDeep
                        stepActive -> waterMain.copy(alpha = 0.72f + i * 0.08f)
                        else -> p.border.copy(alpha = 0.85f)
                    }
                    drawRect(
                        color = stepColor,
                        topLeft = Offset(archLeft + inset * 0.35f, topY),
                        size = Size(archW - inset * 0.7f, stepH + 1f)
                    )
                    // Crisp step riser highlight
                    drawLine(
                        color = Color(0x38FFFFFF),
                        start = Offset(archLeft + inset * 0.35f, topY + 0.8f),
                        end = Offset(archRight - inset * 0.35f, topY + 0.8f),
                        strokeWidth = 1f
                    )
                }

                // Dynamic liquid water overlay rising smoothly inside the archway
                val waterHeight = (floorY - archTopY) * animLevel * 0.72f
                val surfaceY = floorY - waterHeight
                if (waterHeight > 2f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(waterMain.copy(alpha = 0.58f), waterDeep.copy(alpha = 0.82f)),
                            startY = surfaceY,
                            endY = floorY
                        ),
                        topLeft = Offset(archLeft, surfaceY),
                        size = Size(archW, waterHeight + 2f)
                    )
                    drawLine(
                        color = Color(0xAAFFFFFF),
                        start = Offset(archLeft, surfaceY),
                        end = Offset(archRight, surfaceY),
                        strokeWidth = 1.6f
                    )
                }
            }

            // Foreground tide pool floor spanning bottom of facade
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(waterMain.copy(alpha = 0.62f), waterDeep.copy(alpha = 0.75f)),
                    startY = floorY,
                    endY = h
                ),
                topLeft = Offset(0f, floorY),
                size = Size(w, h - floorY + 2f)
            )
            // Crisp hairline arch lip
            drawLine(
                color = Color(0x45FFFFFF),
                start = Offset(0f, floorY),
                end = Offset(w, floorY),
                strokeWidth = 1.2f
            )
        }
    }
}

@Composable
fun SectionPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    val p = LocalTidePalette.current
    val bg = if (selected) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f)
    val fg = if (selected) Color.White else p.textPrimary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.22f) else p.accentSoft)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(badge, fontSize = 10.sp, color = fg, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun AccentBadge(text: String, tint: Color? = null, fg: Color? = null) {
    val p = LocalTidePalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint ?: p.accentSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg ?: p.textPrimary, maxLines = 1)
    }
}

@Composable
fun TideOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    placeholder: String = ""
) {
    val p = LocalTidePalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder, fontSize = 12.sp, color = p.textSecondary.copy(alpha = 0.7f)) }) else null,
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = p.accent,
            unfocusedBorderColor = p.border,
            focusedContainerColor = p.bgWell.copy(alpha = 0.55f),
            unfocusedContainerColor = p.bgWell.copy(alpha = 0.4f),
            focusedTextColor = p.textPrimary,
            unfocusedTextColor = p.textPrimary,
            focusedLabelColor = p.accentDeep,
            unfocusedLabelColor = p.textSecondary
        ),
        modifier = modifier
    )
}
