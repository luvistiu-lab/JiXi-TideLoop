# 记汐 TideLoop v1.0.2 — 源码仓库说明

纯原生跨端英语记忆工作台（北欧建筑极简 × 拱门与潮汐阶梯设计体系）。

## 仓库目录结构
| 目录 | 说明 |
| --- | --- |
| `shared-core/` | Kotlin Multiplatform 共享核心：FSRS-5 记忆引擎、领域模型、增量同步客户端（`/v1/sync/pull` & `/v1/sync/push`）、全量 6 大 Compose 跨端界面、三幕式拱门开屏动画与 3D 呼吸潮汐仪表盘 |
| `android-app/` | 100% 纯原生 Android 客户端（Kotlin + Jetpack Compose，零 WebView 套壳），接入 Share Sheet、相机拍词、相册选图框选 OCR、剪贴板、三级极速 TTS 与 Android 12+ 原生暖砂白启动屏 |
| `windows-app/` | 100% 纯原生 Windows 客户端（Kotlin + Compose Desktop / Skia GPU，零 WebView 套壳），接入剪贴板读图、截屏 OCR 与 SAPI/MediaPlayer 语音 |
| `web-app/` | 独立 React + Vite + TypeScript PWA 前端（已构建至 `web-app/dist/`），与原生端视觉和交互 100% 对齐 |
| `sync-server/` | FastAPI 同步与 AI/OCR/TTS 服务（SQLite 游标增量同步、`version + updatedAtMs` LWW 冲突处理、RapidOCR、YouTube/网页字幕抓取与 `/download/android.apk` 分发） |
| `extension/` | Chrome / Edge MV3 浏览器扩展，支持网页右键划词与 YouTube 字幕页一键推送至服务端 |
| `scripts/` | 图标生成脚本（`generate_icons.py`） |

## 本地测试与构建

### 1. 同步服务端单元测试
```powershell
cd sync-server
.venv\Scripts\python.exe -m unittest discover -s tests -v
```

### 2. Web 端构建
```powershell
cd web-app
npm run build
```

### 3. 共享核心测试、Android APK 与 Windows 安装包
```powershell
$env:JAVA_HOME="D:\Apps\jdk21"
$env:ANDROID_HOME="D:\Apps\Android"
$env:GRADLE_USER_HOME="D:\Apps\gradle"
.\gradlew.bat :shared-core:desktopTest :android-app:assembleDebug :windows-app:createDistributable :windows-app:packageExe :windows-app:packageMsi
```

### 4. 快速启动
- **Windows 桌面端**：双击上层目录的 `启动 记汐 TideLoop Windows 原生客户端.bat`，或安装 `../installers/记汐-TideLoop-Windows-v1.0.2.msi`。
- **服务端 + Web 端**：双击上层目录的 `启动 记汐 TideLoop 同步服务与 Web 端.bat`（监听 `http://0.0.0.0:8787`）。
- **最新发布页**：https://github.com/luvistiu-lab/JiXi-TideLoop/releases/tag/v1.0.2
