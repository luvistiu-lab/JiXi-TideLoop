package app.lexiflow.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    onMutated: (String?, Boolean) -> Unit,
    onGoBooks: () -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val scope = rememberCoroutineScope()
    val snap = remember(uiTick) { repo.snapshot }

    var bank by remember { mutableStateOf(BuiltinCatalog.offlineAssessmentBank) }
    LaunchedEffect(snap.serverUrl) {
        runCatching {
            val remote = KtorSyncClient(snap.serverUrl).fetchAssessmentBank()
            if (remote.size >= 10) bank = remote
        }
    }

    var stage by remember { mutableStateOf("intro") } // intro | testing | result
    var targetCount by remember { mutableStateOf(12) }
    var thetaEst by remember { mutableStateOf(snap.profile.abilityTheta) }
    var answered by remember { mutableStateOf<List<AssessmentAnswer>>(emptyList()) }
    var missed by remember { mutableStateOf<List<AssessmentItem>>(emptyList()) }
    var current by remember { mutableStateOf<AssessmentItem?>(null) }
    var latest by remember(snap.assessments) { mutableStateOf(snap.assessments.lastOrNull()) }

    val shuffledOptions = remember(current?.id) {
        val it = current ?: return@remember emptyList()
        it.options.mapIndexed { idx, txt -> txt to (idx == it.answer) }.shuffled()
    }

    fun startTest(count: Int) {
        val realN = count.coerceAtMost(bank.size)
        targetCount = realN
        thetaEst = 0.0
        answered = emptyList()
        missed = emptyList()
        val first = AdaptiveAssessmentEngine.pickNextAdaptive(bank, 0.0, emptySet())
        current = first
        stage = "testing"
        if (first?.type == "listening") bridge.speakText(first.word, "en-US", 1f, snap.serverUrl)
    }

    fun answerCurrent(isCorrect: Boolean) {
        val q = current ?: return
        if (!isCorrect) missed = missed + q
        val nextAns = answered + AssessmentAnswer(q.id, isCorrect)
        val nextTheta = (thetaEst + if (isCorrect) 0.35 else -0.40).coerceIn(-2.5, 2.5)
        answered = nextAns
        thetaEst = nextTheta

        if (nextAns.size >= targetCount) {
            scope.launch {
                val res = runCatching { KtorSyncClient(snap.serverUrl).evaluateAssessment(nextAns) }
                    .getOrElse { AdaptiveAssessmentEngine.evaluateLocally(bank, nextAns) }
                val rec = AssessmentRecord(
                    id = "assess_${System.currentTimeMillis()}",
                    theta = res.theta,
                    se = res.se,
                    cefrLevel = res.cefrLevel,
                    estimatedVocab = res.estimatedVocab,
                    recommendedDeck = res.recommendedDeck,
                    dimensions = res.dimensions,
                    examReadiness = res.examReadiness,
                    totalQuestions = res.totalQuestions,
                    correctCount = res.correctCount,
                    createdAtMs = System.currentTimeMillis(),
                    updatedAtMs = System.currentTimeMillis(),
                    originDeviceId = snap.deviceId
                )
                repo.recordAssessment(rec, applyToProfile = true)
                latest = rec
                stage = "result"
                onMutated("水平评估完成：${rec.cefrLevel}（词汇量约 ${rec.estimatedVocab}）", true)
            }
            return
        }

        val used = nextAns.map { it.questionId }.toSet()
        val nxt = AdaptiveAssessmentEngine.pickNextAdaptive(bank, nextTheta, used)
        current = nxt
        if (nxt?.type == "listening") bridge.speakText(nxt.word, "en-US", 1f, snap.serverUrl)
    }

    val animProgress by animateFloatAsState(
        targetValue = (answered.size + 1f) / targetCount.coerceAtLeast(1),
        animationSpec = tween(360, easing = FastOutSlowInEasing)
    )
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (stage) {
            "testing" -> {
                val q = current
                if (q != null) {
                    AnimatedContent(
                        targetState = q.id,
                        transitionSpec = {
                            (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 12 } + fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(180)) { -it / 16 } + fadeOut(tween(140)))
                        }
                    ) { _ ->
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        TravertineCard(modifier = Modifier.widthIn(max = 700.dp).fillMaxWidth(), radius = 24.dp, elevation = 3.dp) {
                            Column(modifier = Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    AccentBadge("CAT 自适应测评 · 第 ${answered.size + 1} / $targetCount 题", tint = p.accentSoft, fg = p.accentStrong)
                                    Text("难度参考 ${q.cefr} · θ=${"%.2f".format(thetaEst)}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = p.textSecondary)
                                }
                                LinearProgressIndicator(
                                    progress = { animProgress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                    color = p.accent,
                                    trackColor = p.bgSubtle
                                )
                                Text(q.prompt, fontSize = 13.sp, color = p.textSecondary)
                                if (q.type == "listening") {
                                    Button(
                                        onClick = { bridge.speakText(q.word, "en-US", 1f, snap.serverUrl) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                    ) {
                                        Icon(TideIcons.Volume, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("重新播放音频")
                                    }
                                } else {
                                    Text(
                                        text = if (q.type == "cloze") q.sentence else q.word,
                                        fontSize = if (q.type == "cloze") 20.sp else 36.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif,
                                        color = p.textPrimary
                                    )
                                }
                                if (q.type != "cloze" && q.sentence.isNotBlank()) {
                                    Surface(color = p.bgWell, shape = RoundedCornerShape(12.dp)) {
                                        Text(q.sentence, modifier = Modifier.fillMaxWidth().padding(12.dp), fontSize = 13.sp, color = p.textSecondary)
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    shuffledOptions.forEachIndexed { idx, (optText, ok) ->
                                        Surface(
                                            color = p.bgWell,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, p.border),
                                            modifier = Modifier.fillMaxWidth().clickable { answerCurrent(ok) }
                                        ) {
                                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Box(
                                                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(p.accentSoft),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(('A' + idx).toString(), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = p.accentStrong)
                                                }
                                                Text(optText, fontSize = 14.sp, color = p.textPrimary)
                                            }
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(onClick = { stage = "intro" }) { Text("退出测评", fontSize = 12.sp, color = p.textSecondary) }
                                    TextButton(onClick = { answerCurrent(false) }) { Text("不确定，跳过此题 →", fontSize = 12.sp, color = p.warn) }
                                }
                            }
                        }
                    }
                    }
                }
            }

            else -> {
                val res = latest
                val summaryPane: @Composable () -> Unit = {
                    TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
                        Column(modifier = Modifier.padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            AccentBadge("2PL-IRT 自适应能力模型", tint = p.accentSoft, fg = p.accentStrong)
                            Text("精准测绘你的 CEFR 等级与词汇边界", fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.textPrimary)
                            Text(
                                "系统依据每道题作答实时估算能力值 θ 并最大化费雪信息量选题，同时评估词汇广度、语境推理、听力辨音、拼写精度与学术深度五个维度，结果直接驱动 i+1 智慧选词引擎。",
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = p.textSecondary
                            )
                            Surface(color = p.bgWell, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, p.border)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceAround) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("当前等级", fontSize = 11.sp, color = p.textSecondary)
                                        Text(snap.profile.cefrLevel, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = p.accentStrong)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("估算词汇量", fontSize = 11.sp, color = p.textSecondary)
                                        Text("${snap.profile.estimatedVocab}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("题库规模", fontSize = 11.sp, color = p.textSecondary)
                                        Text("${bank.size} 题", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                    }
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { startTest(10) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                                ) { Text("快速测评 (10题)") }
                                OutlinedButton(onClick = { startTest(15) }, shape = RoundedCornerShape(12.dp)) { Text("标准测评 (15题)") }
                                OutlinedButton(onClick = { startTest(20) }, shape = RoundedCornerShape(12.dp)) { Text("深度诊断 (20题)") }
                            }
                            if (stage == "result" && missed.isNotEmpty()) {
                                HorizontalDivider(color = p.border)
                                Text("本次盲区错词 (${missed.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    missed.forEach { AccentBadge("${it.word} · ${it.cefr}", tint = p.warnSoft, fg = p.warn) }
                                }
                                Button(
                                    onClick = {
                                        val added = repo.importCandidates(
                                            missed.map {
                                                CaptureCandidate(
                                                    word = it.word,
                                                    meaning = it.options.getOrElse(it.answer) { "评估错词" },
                                                    sentence = it.sentence,
                                                    cefrLevel = it.cefr,
                                                    sourceType = SourceTypes.MANUAL,
                                                    sourceLabel = "CAT 水平评估错题"
                                                )
                                            }
                                        )
                                        onMutated("已将 $added 个盲区词加入复习队列", added > 0)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.warn, contentColor = Color.White)
                                ) { Text("一键导入错词到 FSRS-5 队列") }
                            }
                        }
                    }
                }

                val radarPane: @Composable () -> Unit = {
                    TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
                        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (res != null) "五维能力画像 · ${res.cefrLevel} (正确 ${res.correctCount}/${res.totalQuestions})" else "五维能力画像（示例预览）",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            val dims = res?.dimensions ?: mapOf("breadth" to 72, "context" to 66, "listening" to 58, "spelling" to 70, "academic" to 60)
                            val values = listOf(
                                "广度" to (dims["breadth"] ?: 60),
                                "语境" to (dims["context"] ?: 60),
                                "听力" to (dims["listening"] ?: 60),
                                "拼写" to (dims["spelling"] ?: 60),
                                "学术" to (dims["academic"] ?: 60)
                            )
                            RadarChartCanvas(values = values, modifier = Modifier.size(230.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                values.forEach { (k, v) -> AccentBadge("$k $v", tint = p.bgWell, fg = p.textPrimary) }
                            }
                            if (res != null && res.examReadiness.isNotEmpty()) {
                                HorizontalDivider(color = p.border)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    res.examReadiness.forEach { (exam, status) ->
                                        AccentBadge("$exam: $status", tint = p.accentSoft, fg = p.accentDeep)
                                    }
                                }
                                TextButton(onClick = onGoBooks) { Text("查看推荐词书（${res.recommendedDeck.uppercase()}） →", color = p.accentDeep) }
                            }
                        }
                    }
                }

                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { summaryPane(); radarPane() }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1.1f)) { summaryPane() }
                        Box(modifier = Modifier.weight(0.9f)) { radarPane() }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarChartCanvas(values: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    val p = LocalTidePalette.current
    val grow = remember { Animatable(0f) }
    LaunchedEffect(values) {
        grow.snapTo(0.15f)
        grow.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(28.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = minOf(cx, cy)
            val count = values.size
            // Draw 4 concentric pentagon grid rings
            for (level in 1..4) {
                val r = radius * (level / 4f)
                val ring = Path().apply {
                    for (i in 0 until count) {
                        val angle = -PI / 2 + i * 2 * PI / count
                        val x = cx + (r * cos(angle)).toFloat()
                        val y = cy + (r * sin(angle)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(ring, color = p.border, style = Stroke(1.2f))
            }
            // Radial axes
            for (i in 0 until count) {
                val angle = -PI / 2 + i * 2 * PI / count
                drawLine(p.border, Offset(cx, cy), Offset(cx + (radius * cos(angle)).toFloat(), cy + (radius * sin(angle)).toFloat()), 1f)
            }
            // Data polygon growing smoothly outward
            val dataPath = Path().apply {
                values.forEachIndexed { i, (_, score) ->
                    val frac = ((score.coerceIn(10, 100)) / 100f) * grow.value
                    val angle = -PI / 2 + i * 2 * PI / count
                    val x = cx + (radius * frac * cos(angle)).toFloat()
                    val y = cy + (radius * frac * sin(angle)).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(dataPath, color = p.accent.copy(alpha = 0.28f))
            drawPath(dataPath, color = p.accentDeep, style = Stroke(2.4f))
            values.forEachIndexed { i, (_, score) ->
                val frac = ((score.coerceIn(10, 100)) / 100f) * grow.value
                val angle = -PI / 2 + i * 2 * PI / count
                drawCircle(p.accentDeep, radius = 4.2f, center = Offset(cx + (radius * frac * cos(angle)).toFloat(), cy + (radius * frac * sin(angle)).toFloat()))
            }
        }
        // Axis corner labels positioned cleanly around the chart
        Text(values.getOrNull(0)?.first.orEmpty(), fontSize = 11.sp, color = p.textSecondary, modifier = Modifier.align(Alignment.TopCenter))
        Text(values.getOrNull(1)?.first.orEmpty(), fontSize = 11.sp, color = p.textSecondary, modifier = Modifier.align(Alignment.CenterEnd).padding(top = 0.dp, end = 2.dp))
        Text(values.getOrNull(2)?.first.orEmpty(), fontSize = 11.sp, color = p.textSecondary, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 36.dp))
        Text(values.getOrNull(3)?.first.orEmpty(), fontSize = 11.sp, color = p.textSecondary, modifier = Modifier.align(Alignment.BottomStart).padding(start = 36.dp))
        Text(values.getOrNull(4)?.first.orEmpty(), fontSize = 11.sp, color = p.textSecondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 2.dp), textAlign = TextAlign.Start)
    }
}
