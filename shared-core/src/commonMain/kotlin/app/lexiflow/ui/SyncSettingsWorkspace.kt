package app.lexiflow.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lexiflow.core.*
import app.lexiflow.sync.KtorSyncClient
import app.lexiflow.sync.TideVaultRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncSettingsWorkspace(
    repo: TideVaultRepository,
    bridge: TidePlatformBridge,
    uiTick: Int,
    onMutated: (String?, Boolean) -> Unit,
    compact: Boolean
) {
    val p = LocalTidePalette.current
    val scope = rememberCoroutineScope()
    val snap = remember(uiTick) { repo.snapshot }

    var serverUrl by remember { mutableStateOf(snap.serverUrl) }
    var username by remember { mutableStateOf(snap.username) }
    var password by remember { mutableStateOf("") }
    var byokBase by remember { mutableStateOf(snap.byok.baseUrl) }
    var byokKey by remember { mutableStateOf(snap.byok.apiKey) }
    var byokModel by remember { mutableStateOf(snap.byok.model) }
    var gistToken by remember { mutableStateOf(snap.gistToken) }
    var gistId by remember { mutableStateOf(snap.gistId) }
    var davUrl by remember { mutableStateOf(snap.webdavUrl) }
    var davUser by remember { mutableStateOf(snap.webdavUser) }
    var davPass by remember { mutableStateOf(snap.webdavPass) }
    var lanUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(snap.serverUrl) {
        runCatching { lanUrls = KtorSyncClient(snap.serverUrl).fetchSystemInfo().lanUrls }
    }

    val syncCard: @Composable () -> Unit = {
        TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("记汐 TideLoop 多端增量云同步", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("账号：${snap.username.ifBlank { "未登录" }} · 游标 #${snap.cursor} · 待推变更 ${snap.dirtyCardIds.size} 条", fontSize = 11.sp, color = p.textSecondary)
                    }
                    AccentBadge(
                        if (snap.accessToken.isNotBlank()) "已连接" else "离线模式",
                        tint = if (snap.accessToken.isNotBlank()) p.successSoft else p.bgSubtle,
                        fg = if (snap.accessToken.isNotBlank()) p.success else p.textSecondary
                    )
                }
                TideOutlinedField(serverUrl, { serverUrl = it }, "同步服务器地址", Modifier.fillMaxWidth(), placeholder = "例如 http://10.55.88.213:8787")
                if (bridge.shortPlatformTag == "Android" && (serverUrl.contains("127.0.0.1") || serverUrl.contains("localhost"))) {
                    Surface(
                        color = p.warnSoft,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, p.warn.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "提示：手机真机无法通过 127.0.0.1 访问电脑服务，请改为同一 Wi-Fi 下的电脑局域网地址（例如 http://10.55.88.213:8787），或在模拟器使用 http://10.0.2.2:8787。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = p.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionPillChip("填入局域网示例", selected = false, onClick = { serverUrl = "http://10.55.88.213:8787" })
                                SectionPillChip("模拟器地址", selected = false, onClick = { serverUrl = "http://10.0.2.2:8787" })
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TideOutlinedField(username, { username = it }, "用户名", Modifier.weight(1f))
                    TideOutlinedField(password, { password = it }, "密码", Modifier.weight(1f), isPassword = true)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            runCatching {
                                repo.authenticate(true, serverUrl, username, password)
                                onMutated("注册并登录成功，正在同步...", true)
                            }.onFailure { onMutated("注册失败：${it.message}", false) }
                        }
                    }, shape = RoundedCornerShape(10.dp)) { Text("注册账号", fontSize = 12.sp) }
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    repo.authenticate(false, serverUrl, username, password)
                                    onMutated("登录成功，已开启自动增量同步", true)
                                }.onFailure { onMutated("登录失败：${it.message}", false) }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                    ) { Text("登录并同步", fontSize = 12.sp) }
                    OutlinedButton(onClick = { onMutated("正在拉取与推送增量变更...", true) }, shape = RoundedCornerShape(10.dp)) {
                        Icon(TideIcons.Refresh, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("立即同步", fontSize = 12.sp)
                    }
                    if (snap.accessToken.isNotBlank()) {
                        TextButton(onClick = { repo.logout(); onMutated("已退出云同步账号", false) }) {
                            Text("退出登录", fontSize = 12.sp, color = p.warn)
                        }
                    }
                }
                if (lanUrls.isNotEmpty()) {
                    Surface(color = p.bgWell, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, p.border)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("局域网多端直连地址（Android/手机浏览器填入即可同步）", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                            lanUrls.forEach { u ->
                                Text(u, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = p.accentStrong)
                            }
                        }
                    }
                }
            }
        }
    }

    val disciplineCard: @Composable () -> Unit = {
        TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("潮汐自律契约 & 建筑主题", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(ContractModes.GENTLE, "微澜温和", "零扣水压"),
                        Triple(ContractModes.STANDARD, "潮汐标准", "错 -10%"),
                        Triple(ContractModes.STRICT, "激流严苛", "错 -20%")
                    ).forEach { (k, title, desc) ->
                        val sel = snap.discipline.contract == k
                        Surface(
                            color = if (sel) p.accentSoft else p.bgWell,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (sel) p.accent else p.border),
                            modifier = Modifier.weight(1f).clickable {
                                repo.updateDiscipline { it.copy(contract = k) }
                                onMutated("已切换自律契约：$title", true)
                            }
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text(desc, fontSize = 10.sp, color = p.textSecondary)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { val (_, msg) = repo.buyShopItem("heal"); onMutated(msg, true) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { Text("涨潮 +40% · 60币", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = { val (_, msg) = repo.buyShopItem("shield"); onMutated(msg, true) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { Text("护盾 x${snap.discipline.shields} · 100币", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                }
                HorizontalDivider(color = p.border)
                Text("建筑色板主题", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("default" to "暖砂日光", "dark" to "暗夜深汐", "forest" to "北欧苔原", "parchment" to "羊皮书卷").forEach { (id, lbl) ->
                        SectionPillChip(lbl, selected = snap.discipline.theme == id, onClick = {
                            repo.updateDiscipline { it.copy(theme = id) }
                            onMutated("已切换主题：$lbl", true)
                        })
                    }
                }
            }
        }
    }

    val byokCard: @Composable () -> Unit = {
        TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("BYOK 视觉 / 对话大模型（可选）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Text("本地 RapidOCR 已默认启用；填写 OpenAI 兼容多模态 Key 后可增强复杂截图识别与 AI 短文编织。", fontSize = 11.sp, color = p.textSecondary)
                TideOutlinedField(byokBase, { byokBase = it }, "Base URL（如 https://api.openai.com/v1）", Modifier.fillMaxWidth())
                if (compact) {
                    TideOutlinedField(byokKey, { byokKey = it }, "API Key", Modifier.fillMaxWidth(), isPassword = true)
                    TideOutlinedField(byokModel, { byokModel = it }, "Model", Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TideOutlinedField(byokKey, { byokKey = it }, "API Key", Modifier.weight(1.2f), isPassword = true)
                        TideOutlinedField(byokModel, { byokModel = it }, "Model", Modifier.weight(0.8f))
                    }
                }
                Button(
                    onClick = {
                        repo.updateSettings(serverUrl, ByokSettings(byokBase.trim(), byokKey.trim(), byokModel.trim()))
                        onMutated("服务器与 BYOK 模型配置已保存", false)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accentDeep, contentColor = Color.White)
                ) { Text("保存本地配置", fontSize = 12.sp) }
            }
        }
    }

    val cloudAdapterCard: @Composable () -> Unit = {
        TravertineCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("免服务器私人云备份 (GitHub Gist / WebDAV)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                if (compact) {
                    TideOutlinedField(gistToken, { gistToken = it }, "GitHub PAT (gist)", Modifier.fillMaxWidth(), isPassword = true)
                    TideOutlinedField(gistId, { gistId = it }, "Gist ID (可留空)", Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TideOutlinedField(gistToken, { gistToken = it }, "GitHub PAT (gist)", Modifier.weight(1f), isPassword = true)
                        TideOutlinedField(gistId, { gistId = it }, "Gist ID (可留空)", Modifier.weight(0.7f))
                    }
                }
                OutlinedButton(
                    enabled = !busy && gistToken.isNotBlank(),
                    onClick = {
                        busy = true
                        repo.updateCloudCredentials(gistToken = gistToken, gistId = gistId)
                        scope.launch {
                            runCatching {
                                val res = KtorSyncClient(serverUrl).syncGist(gistToken, gistId, repo.snapshotAsJsonObject())
                                gistId = res.gistId
                                repo.updateCloudCredentials(gistId = res.gistId)
                                onMutated("GitHub Gist 同步成功 (${res.gistId.take(8)})", false)
                            }.onFailure { onMutated("Gist 同步失败：${it.message}", false) }
                            busy = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("推送至 GitHub 私有 Gist", fontSize = 12.sp) }
                HorizontalDivider(color = p.border)
                TideOutlinedField(davUrl, { davUrl = it }, "WebDAV 地址（如坚果云）", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TideOutlinedField(davUser, { davUser = it }, "账号邮箱", Modifier.weight(1f))
                    TideOutlinedField(davPass, { davPass = it }, "应用密码", Modifier.weight(1f), isPassword = true)
                }
                OutlinedButton(
                    enabled = !busy && davUrl.isNotBlank(),
                    onClick = {
                        busy = true
                        repo.updateCloudCredentials(webdavUrl = davUrl, webdavUser = davUser, webdavPass = davPass)
                        scope.launch {
                            runCatching {
                                KtorSyncClient(serverUrl).syncWebDav(davUrl, davUser, davPass, repo.snapshotAsJsonObject())
                                onMutated("WebDAV 云备份成功", false)
                            }.onFailure { onMutated("WebDAV 失败：${it.message}", false) }
                            busy = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("同步至 WebDAV", fontSize = 12.sp) }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (compact) {
            syncCard(); disciplineCard(); byokCard(); cloudAdapterCard()
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(modifier = Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    syncCard(); byokCard()
                }
                Column(modifier = Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    disciplineCard(); cloudAdapterCard()
                }
            }
        }
    }
}
