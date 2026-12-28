package app.lexiflow.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * 3-Act Nordic Architectural Splash Animation (~1.95s):
 * Act 1 (0–650ms): 3D Archway alcove reveals with sweeping 45° morning sunlight beam.
 * Act 2 (300–1450ms): 4 dual-tone limestone steps stagger in; dual-harmonic tide water rises.
 * Act 3 (650–1950ms): Editorial serif brand lockup & live vault readiness badge gently rise.
 */
@Composable
fun TideSplashOverlay(
    tidePercent: Int,
    dueCount: Int,
    streakDays: Int,
    onFinished: () -> Unit
) {
    val p = LocalTidePalette.current
    val archReveal = remember { Animatable(0f) }
    val sunSweep = remember { Animatable(0f) }
    val stepsProgress = remember { Animatable(0f) }
    val waterRise = remember { Animatable(0f) }
    val titleReveal = remember { Animatable(0f) }
    val subReveal = remember { Animatable(0f) }

    val inf = rememberInfiniteTransition()
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val moteFloat by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    val targetTide = (tidePercent.coerceIn(28, 100)) / 100f

    LaunchedEffect(Unit) {
        launch { archReveal.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
        launch {
            delay(160)
            sunSweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
        launch {
            delay(220)
            stepsProgress.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
        }
        launch {
            delay(340)
            waterRise.animateTo(targetTide, tween(1060, easing = FastOutSlowInEasing))
        }
        launch {
            delay(560)
            titleReveal.animateTo(1f, tween(640, easing = FastOutSlowInEasing))
        }
        launch {
            delay(820)
            subReveal.animateTo(1f, tween(540, easing = FastOutSlowInEasing))
        }
        delay(2050)
        onFinished()
    }

    val skipInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        p.bgCanvas,
                        if (p.isDark) Color(0xFF141C23) else Color(0xFFECE2D5)
                    )
                )
            )
            .clickable(interactionSource = skipInteraction, indication = null, onClick = onFinished)
    ) {
        // Ambient Nordic sun halo drifting across top-right corner
        Canvas(modifier = Modifier.fillMaxSize()) {
            val haloX = size.width * (0.76f - 0.14f * sunSweep.value)
            val haloY = size.height * 0.18f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (p.isDark) Color(0x2088A4B8) else Color(0x52FFFFFF),
                        Color.Transparent
                    ),
                    center = Offset(haloX, haloY),
                    radius = size.width * 0.72f
                ),
                center = Offset(haloX, haloY),
                radius = size.width * 0.72f
            )
            // Subtle floating sunlit dust motes
            val motes = listOf(0.18f to 0.28f, 0.78f to 0.24f, 0.24f to 0.62f, 0.82f to 0.56f, 0.50f to 0.16f)
            motes.forEachIndexed { idx, (mx, my) ->
                val yOffset = ((moteFloat + idx * 0.21f) % 1f) * 34f
                val alpha = (sin((moteFloat + idx * 0.37f) * PI).toFloat() * 0.45f * archReveal.value).coerceIn(0f, 0.5f)
                drawCircle(
                    color = if (p.isDark) Color(0xFFA7B8C6).copy(alpha = alpha) else Color(0xFFFFFFFF).copy(alpha = alpha + 0.1f),
                    radius = (2.5f + idx % 3) * 1.4f,
                    center = Offset(size.width * mx, size.height * my - yOffset)
                )
            }
        }

        // Top-right Skip Pill
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 20.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(p.bgCard.copy(alpha = 0.75f))
                .border(1.dp, p.border, RoundedCornerShape(99.dp))
                .clickable(onClick = onFinished)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text("跳过", fontSize = 11.sp, color = p.textSecondary, fontWeight = FontWeight.Medium)
        }

        // Centered Architectural Hero Monument
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            val archScale = 0.90f + 0.10f * archReveal.value
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .graphicsLayer {
                        scaleX = archScale
                        scaleY = archScale
                        alpha = archReveal.value
                    }
                    .shadow(
                        elevation = if (p.isDark) 0.dp else 18.dp,
                        shape = RoundedCornerShape(44.dp),
                        ambientColor = Color(0x2B465B6B),
                        spotColor = Color(0x25465B6B)
                    )
            ) {
                SplashArchMonumentCanvas(
                    sunSweep = sunSweep.value,
                    stepsProgress = stepsProgress.value,
                    waterLevel = waterRise.value,
                    wavePhase = wavePhase,
                    isEbb = tidePercent < 35,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = titleReveal.value
                    translationY = (1f - titleReveal.value) * 20f
                }
            ) {
                Text(
                    "NORDIC MEMORY ARCHITECTURE",
                    fontSize = 9.sp,
                    letterSpacing = 2.6.sp,
                    color = p.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "记汐 · TideLoop",
                    fontSize = 31.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    color = p.textPrimary,
                    letterSpacing = 0.5.sp
                )
                Text(
                    "潮汐有信 · 记忆留痕",
                    fontSize = 13.sp,
                    color = p.accent,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Live Vault Readiness Status Pill
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = subReveal.value
                        translationY = (1f - subReveal.value) * 14f
                    }
                    .clip(RoundedCornerShape(99.dp))
                    .background(p.bgCard.copy(alpha = 0.85f))
                    .border(1.dp, p.border, RoundedCornerShape(99.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("潮位 $tidePercent%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (tidePercent < 35) p.warn else p.accentStrong)
                Text("·", fontSize = 11.sp, color = p.border)
                Text("待复习 $dueCount 词", fontSize = 11.sp, color = p.textPrimary)
                Text("·", fontSize = 11.sp, color = p.border)
                Text("连汐 $streakDays 天", fontSize = 11.sp, color = p.textSecondary)
            }
        }

        // Minimalist bottom hairline progress bar
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .width(120.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(p.border.copy(alpha = 0.6f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((waterRise.value / targetTide.coerceAtLeast(0.1f)).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (tidePercent < 35) p.warn else p.accentDeep)
            )
        }
    }
}

@Composable
private fun SplashArchMonumentCanvas(
    sunSweep: Float,
    stepsProgress: Float,
    waterLevel: Float,
    wavePhase: Float,
    isEbb: Boolean,
    modifier: Modifier = Modifier
) {
    val p = LocalTidePalette.current
    val waterTop = if (isEbb) Color(0xFFD9A55A) else Color(0xFF93ADC0)
    val waterMain = if (isEbb) p.warn else p.accent
    val waterDeep = if (isEbb) Color(0xFF96631E) else Color(0xFF476072)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.225f, w * 0.225f)
        val outerPath = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, corner))
        }
        clipPath(outerPath) {
            // Outer travertine sandstone facade
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(p.archWallOuter, p.archWallOuter.copy(alpha = 0.86f)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            // Sweeping 45° morning sunlight shadow across outer facade
            val sweepShift = (sunSweep - 0.5f) * w * 0.16f
            val outerShadow = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.66f + sweepShift, 0f)
                lineTo(0f, h * 0.58f + sweepShift * 0.6f)
                close()
            }
            drawPath(outerShadow, color = Color(0x16000000))

            // 3D Archway jamb outer contour
            val archLeft = w * 0.215f
            val archRight = w * 0.785f
            val archW = archRight - archLeft
            val archTopY = h * 0.18f
            val floorY = h * 0.80f

            val jambPath = Path().apply {
                moveTo(archLeft, floorY)
                lineTo(archLeft, archTopY + archW / 2f)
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

            // Recessed Inner Sanctuary
            val depth = w * 0.058f
            val inLeft = archLeft + depth
            val inRight = archRight - depth * 0.28f
            val inW = inRight - inLeft
            val inTopY = archTopY + depth * 0.62f

            val innerPath = Path().apply {
                moveTo(inLeft, floorY)
                lineTo(inLeft, inTopY + inW / 2f)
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
                // Sweeping morning light shaft inside the alcove
                val beamShift = (1f - sunSweep) * inW * 0.55f
                val beam = Path().apply {
                    moveTo(inLeft + inW * 0.18f - beamShift * 0.3f, inTopY)
                    lineTo(inRight + 4f, inTopY)
                    lineTo(inRight + 4f, floorY)
                    lineTo(inLeft - 4f, floorY * 0.78f + beamShift * 0.25f)
                    close()
                }
                drawPath(beam, color = p.archSunBeam)

                // 4 Staggered 3D Tide Steps rising gracefully
                val stepTotalH = h * 0.26f
                val stepH = stepTotalH / 4f
                for (i in 0 until 4) {
                    val stagger = ((stepsProgress - i * 0.12f) / 0.55f).coerceIn(0f, 1f)
                    if (stagger <= 0f) continue
                    val dropOffset = (1f - stagger) * stepH * 1.4f
                    val topY = floorY - stepH * (4 - i) + dropOffset
                    val riserY = topY + stepH * 0.34f
                    drawRect(
                        color = waterTop.copy(alpha = (0.88f - i * 0.04f) * stagger),
                        topLeft = Offset(inLeft - 2f, topY),
                        size = Size(inW + 4f, stepH * 0.34f + 0.8f)
                    )
                    drawRect(
                        color = waterDeep.copy(alpha = (0.72f + i * 0.06f) * stagger),
                        topLeft = Offset(inLeft - 2f, riserY),
                        size = Size(inW + 4f, stepH * 0.66f + 1.2f)
                    )
                    drawLine(
                        color = Color(0x55FFFFFF).copy(alpha = stagger),
                        start = Offset(inLeft, topY + 0.8f),
                        end = Offset(inRight, topY + 0.8f),
                        strokeWidth = 1.2f
                    )
                }

                // Dual-harmonic liquid tide wave rising smoothly
                val waterHeight = (floorY - inTopY) * waterLevel * 0.62f
                val baseY = floorY - waterHeight
                if (waterHeight > 2f) {
                    val backWave = Path().apply {
                        moveTo(inLeft - 4f, floorY + 4f)
                        val segs = 28
                        for (s in 0..segs) {
                            val f = s.toFloat() / segs
                            val x = inLeft - 4f + (inW + 8f) * f
                            val y = baseY - 2f + sin(f * 2.4 * PI + wavePhase + 1.6f).toFloat() * (h * 0.022f)
                            lineTo(x, y)
                        }
                        lineTo(inRight + 4f, floorY + 4f)
                        close()
                    }
                    drawPath(backWave, color = waterTop.copy(alpha = 0.42f))

                    val frontWave = Path().apply {
                        moveTo(inLeft - 4f, floorY + 4f)
                        val segs = 28
                        for (s in 0..segs) {
                            val f = s.toFloat() / segs
                            val x = inLeft - 4f + (inW + 8f) * f
                            val y = baseY +
                                sin(f * 2.0 * PI + wavePhase).toFloat() * (h * 0.022f) +
                                sin(f * 4.0 * PI - wavePhase * 1.3f).toFloat() * (h * 0.008f)
                            lineTo(x, y)
                        }
                        lineTo(inRight + 4f, floorY + 4f)
                        close()
                    }
                    drawPath(
                        frontWave,
                        brush = Brush.verticalGradient(
                            colors = listOf(waterMain.copy(alpha = 0.70f), waterDeep.copy(alpha = 0.90f)),
                            startY = baseY,
                            endY = floorY
                        )
                    )
                    val crest = Path().apply {
                        val segs = 28
                        for (s in 0..segs) {
                            val f = s.toFloat() / segs
                            val x = inLeft - 4f + (inW + 8f) * f
                            val y = baseY +
                                sin(f * 2.0 * PI + wavePhase).toFloat() * (h * 0.022f) +
                                sin(f * 4.0 * PI - wavePhase * 1.3f).toFloat() * (h * 0.008f)
                            if (s == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    drawPath(crest, color = Color(0xD8FFFFFF), style = Stroke(2.2f))
                }
            }

            // Foreground tranquil tide pool reflecting the archway
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(waterMain.copy(alpha = 0.74f), waterDeep.copy(alpha = 0.92f)),
                    startY = floorY,
                    endY = h
                ),
                topLeft = Offset(0f, floorY),
                size = Size(w, h - floorY + 2f)
            )
            // Subtle reflection line beneath arch
            drawLine(
                color = Color(0x66FFFFFF),
                start = Offset(archLeft, floorY + 1f),
                end = Offset(archRight, floorY + 1f),
                strokeWidth = 1.6f
            )
        }
    }
}
