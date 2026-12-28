package app.lexiflow.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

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
    val accentStrong: Color,
    val accentSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val success: Color,
    val successSoft: Color,
    val archWallOuter: Color,
    val archWallInner: Color,
    val archJamb: Color,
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
        accent = Color(0xFF8FB0C6),
        accentDeep = Color(0xFF4A6D86),
        accentStrong = Color(0xFFC9DFEE),
        accentSoft = Color(0xFF2B4050),
        warn = Color(0xFFE6A84C),
        warnSoft = Color(0xFF433520),
        success = Color(0xFF66B2A0),
        successSoft = Color(0xFF1E3732),
        archWallOuter = Color(0xFF334452),
        archWallInner = Color(0xFF202D37),
        archJamb = Color(0xFF1A242D),
        archSunBeam = Color(0x2EF4EFE8)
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
        accentStrong = Color(0xFF314A3E),
        accentSoft = Color(0xFFDDE7E1),
        warn = Color(0xFFC48A3A),
        warnSoft = Color(0xFFF5EAD7),
        success = Color(0xFF437A67),
        successSoft = Color(0xFFDFEFE8),
        archWallOuter = Color(0xFFDFDCD0),
        archWallInner = Color(0xFFEDECE3),
        archJamb = Color(0xFFC6C2B4),
        archSunBeam = Color(0x52FFFFFF)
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
        accentStrong = Color(0xFF805419),
        accentSoft = Color(0xFFF4E6D0),
        warn = Color(0xFFB85D3B),
        warnSoft = Color(0xFFF6E3DC),
        success = Color(0xFF467A6E),
        successSoft = Color(0xFFE1EFEA),
        archWallOuter = Color(0xFFE5D4BE),
        archWallInner = Color(0xFFF3E9DA),
        archJamb = Color(0xFFCCBA9F),
        archSunBeam = Color(0x5EFFFFFF)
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
        accentStrong = Color(0xFF3E5262),
        accentSoft = Color(0xFFE2E9EE),
        warn = Color(0xFFC48A3A),
        warnSoft = Color(0xFFF5E9D6),
        success = Color(0xFF467A6E),
        successSoft = Color(0xFFE1EFEA),
        archWallOuter = Color(0xFFE7D8C7),
        archWallInner = Color(0xFFF5EFE7),
        archJamb = Color(0xFFCBB8A3),
        archSunBeam = Color(0x6BFFFFFF)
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
 * Tactile spring press scale + ripple-free click modifier used across cards, pills, and CTAs.
 */
fun Modifier.tideSpringClickable(
    enabled: Boolean = true,
    pressScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        )
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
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
            ambientColor = Color(0x22465B6B),
            spotColor = Color(0x1B465B6B)
        ),
        color = fill ?: p.bgCard,
        shape = RoundedCornerShape(radius),
        border = BorderStroke(1.dp, borderColor ?: p.border)
    ) {
        Column(content = content)
    }
}

/**
 * Signature #10 3D Nordic Architectural Archway & 4-Step Tide Water Gauge
 * with recessed jamb thickness, dual-tone steps, sunlight beam, and breathing sine wave.
 */
@Composable
fun ArchTideGaugeCanvas(
    tidePercent: Int,
    modifier: Modifier = Modifier,
    animatedWave: Boolean = true
) {
    val p = LocalTidePalette.current
    val target = (tidePercent.coerceIn(0, 100)) / 100f
    val animLevel by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
    )
    val inf = rememberInfiniteTransition()
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val phase = if (animatedWave) wavePhase else 0f
    val isEbb = tidePercent < 35
    val waterTop = if (isEbb) Color(0xFFD5A158) else Color(0xFF8CA6B8)
    val waterMain = if (isEbb) p.warn else p.accent
    val waterDeep = if (isEbb) Color(0xFF9C6923) else Color(0xFF4F6779)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.22f, w * 0.22f)
        val framePath = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, corner))
        }
        clipPath(framePath) {
            // Outer sandstone facade gradient
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(p.archWallOuter, p.archWallOuter.copy(alpha = 0.88f)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            // 45° architectural diagonal sun shadow on upper-left wall
            val outerShadow = Path().apply {
                moveTo(0f, 0f); lineTo(w * 0.64f, 0f); lineTo(0f, h * 0.56f); close()
            }
            drawPath(outerShadow, color = Color(0x14000000))

            // 3D Archway Outer Jamb / Soffit depth
            val archLeft = w * 0.22f
            val archRight = w * 0.78f
            val archW = archRight - archLeft
            val archRadius = archW / 2f
            val archTopY = h * 0.19f
            val springY = archTopY + archRadius
            val floorY = h * 0.80f

            val jambPath = Path().apply {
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
            drawPath(jambPath, color = p.archJamb)

            // Recessed Inner Alcove shifted slightly right to expose 3D thickness on left wall & arch soffit
            val depth = w * 0.055f
            val inLeft = archLeft + depth
            val inRight = archRight - depth * 0.35f
            val inW = inRight - inLeft
            val inTopY = archTopY + depth * 0.65f
            val inSpringY = inTopY + inW / 2f

            val innerPath = Path().apply {
                moveTo(inLeft, floorY)
                lineTo(inLeft, inSpringY)
                arcTo(
                    rect = Rect(inLeft, inTopY, inRight, inTopY + inW),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                lineTo(inRight, floorY)
                close()
            }
            drawPath(innerPath, color = p.archWallInner)

            clipPath(innerPath) {
                // Soft warm diagonal Nordic morning beam
                val beam = Path().apply {
                    moveTo(inLeft + inW * 0.14f, inTopY)
                    lineTo(inRight + 2f, inTopY)
                    lineTo(inRight + 2f, floorY)
                    lineTo(inLeft - 2f, floorY * 0.82f)
                    close()
                }
                drawPath(beam, color = p.archSunBeam)

                // 4 Architectural Dual-Tone Steps (lit tread + shadowed riser)
                val stepTotalH = h * 0.25f
                val stepH = stepTotalH / 4f
                for (i in 0 until 4) {
                    val topY = floorY - stepH * (4 - i)
                    val riserY = topY + stepH * 0.34f
                    val stepActive = animLevel >= (0.18f + (3 - i) * 0.19f)
                    val treadColor = if (stepActive) waterTop.copy(alpha = 0.88f) else p.border.copy(alpha = 0.85f)
                    val riserColor = if (stepActive) waterDeep.copy(alpha = 0.78f + i * 0.05f) else p.archJamb.copy(alpha = 0.8f)

                    drawRect(treadColor, Offset(inLeft - 2f, topY), Size(inW + 4f, stepH * 0.34f + 0.8f))
                    drawRect(riserColor, Offset(inLeft - 2f, riserY), Size(inW + 4f, stepH * 0.66f + 1.2f))
                    drawLine(
                        color = Color(0x42FFFFFF),
                        start = Offset(inLeft, topY + 0.6f),
                        end = Offset(inRight, topY + 0.6f),
                        strokeWidth = 0.9f
                    )
                }

                // Dynamic liquid water overlay with breathing sine crest
                val waterHeight = (floorY - inTopY) * animLevel * 0.64f
                val baseSurfaceY = floorY - waterHeight
                if (waterHeight > 2f) {
                    val amp = (h * 0.018f).coerceAtLeast(1.1f)
                    val wavePath = Path().apply {
                        moveTo(inLeft - 2f, floorY + 2f)
                        val segments = 16
                        for (s in 0..segments) {
                            val frac = s.toFloat() / segments
                            val px = inLeft - 2f + (inW + 4f) * frac
                            val py = baseSurfaceY + sin(frac * 2 * PI + phase).toFloat() * amp
                            lineTo(px, py)
                        }
                        lineTo(inRight + 2f, floorY + 2f)
                        close()
                    }
                    drawPath(
                        wavePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(waterMain.copy(alpha = 0.56f), waterDeep.copy(alpha = 0.82f)),
                            startY = baseSurfaceY,
                            endY = floorY
                        )
                    )
                    val crestPath = Path().apply {
                        val segments = 16
                        for (s in 0..segments) {
                            val frac = s.toFloat() / segments
                            val px = inLeft - 2f + (inW + 4f) * frac
                            val py = baseSurfaceY + sin(frac * 2 * PI + phase).toFloat() * amp
                            if (s == 0) moveTo(px, py) else lineTo(px, py)
                        }
                    }
                    drawPath(crestPath, color = Color(0xC0FFFFFF), style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f))
                }
            }

            // Foreground tide pool floor spanning bottom of facade
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(waterMain.copy(alpha = 0.70f), waterDeep.copy(alpha = 0.86f)),
                    startY = floorY,
                    endY = h
                ),
                topLeft = Offset(0f, floorY),
                size = Size(w, h - floorY + 2f)
            )
            drawLine(
                color = Color(0x52FFFFFF),
                start = Offset(0f, floorY),
                end = Offset(w, floorY),
                strokeWidth = 1.1f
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
    val bg by animateColorAsState(
        targetValue = if (selected) p.accentDeep else p.bgSubtle.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 200)
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else p.textPrimary,
        animationSpec = tween(durationMillis = 200)
    )
    Row(
        modifier = modifier
            .tideSpringClickable(pressScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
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
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg ?: p.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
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
    placeholder: String = "",
    isPassword: Boolean = false
) {
    val p = LocalTidePalette.current
    var passwordVisible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
        placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder, fontSize = 12.sp, color = p.textSecondary.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis) }) else null,
        singleLine = singleLine,
        maxLines = maxLines,
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword) {
            {
                Text(
                    if (passwordVisible) "隐藏" else "显示",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = p.accentStrong,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { passwordVisible = !passwordVisible }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = p.accent,
            unfocusedBorderColor = p.border,
            focusedContainerColor = p.bgWell.copy(alpha = 0.55f),
            unfocusedContainerColor = p.bgWell.copy(alpha = 0.4f),
            focusedTextColor = p.textPrimary,
            unfocusedTextColor = p.textPrimary,
            focusedLabelColor = p.accentStrong,
            unfocusedLabelColor = p.textSecondary
        ),
        modifier = modifier
    )
}
