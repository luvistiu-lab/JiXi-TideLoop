"""
Multi-Tier Real OCR & Desktop Screen Capture Engine:
- Pillow preprocessing (RGB, contrast boost, 2x Lanczos upscaling for small subtitles)
- Tier 1: RapidOCR (local neural ONNX OCR, works offline on Windows/Linux/Docker)
- Tier 2: Windows native WinRT Windows.Media.Ocr fallback
- Tier 3: Optional BYOK Multimodal Vision LLM
- Desktop Screen Capture via mss
"""
import base64
import io
import os
import subprocess
import tempfile
from typing import Any, Dict, List, Optional, Tuple
from PIL import Image, ImageEnhance, ImageOps

_RAPID_ENGINE = None
_RAPID_INIT_FAILED = False


def _get_rapidocr():
    global _RAPID_ENGINE, _RAPID_INIT_FAILED
    if _RAPID_INIT_FAILED:
        return None
    if _RAPID_ENGINE is not None:
        return _RAPID_ENGINE
    try:
        from rapidocr import RapidOCR
        _RAPID_ENGINE = RapidOCR()
        return _RAPID_ENGINE
    except Exception:
        try:
            from rapidocr_onnxruntime import RapidOCR as RapidLegacy
            _RAPID_ENGINE = RapidLegacy()
            return _RAPID_ENGINE
        except Exception:
            _RAPID_INIT_FAILED = True
            return None


def is_rapidocr_available() -> bool:
    return _get_rapidocr() is not None


def decode_data_url_to_image(data_url: str) -> Image.Image:
    if "," in data_url and data_url.startswith("data:"):
        _, b64 = data_url.split(",", 1)
    else:
        b64 = data_url
    raw = base64.b64decode(b64)
    img = Image.open(io.BytesIO(raw))
    return ImageOps.exif_transpose(img).convert("RGB")


def preprocess_for_ocr(img: Image.Image) -> Image.Image:
    w, h = img.size
    if w < 800:
        scale = 2 if w >= 320 else 3
        img = img.resize((w * scale, h * scale), Image.Resampling.LANCZOS)
    # Gentle contrast boost helps subtitle text on dark/gradient backgrounds
    img = ImageEnhance.Contrast(img).enhance(1.25)
    return img


def _run_rapidocr(img: Image.Image) -> Tuple[str, List[str]]:
    engine = _get_rapidocr()
    if engine is None:
        return "", []
    import numpy as np
    arr = np.array(img)
    res = engine(arr)
    lines: List[str] = []
    # rapidocr v3 returns RapidOCROutput with .txts
    if hasattr(res, "txts") and res.txts:
        lines = [str(t).strip() for t in res.txts if str(t).strip()]
    elif isinstance(res, tuple) and res[0]:
        for item in res[0]:
            if isinstance(item, (list, tuple)) and len(item) >= 2:
                txt = str(item[1]).strip()
                if txt:
                    lines.append(txt)
    elif isinstance(res, list):
        for item in res:
            if isinstance(item, (list, tuple)) and len(item) >= 2:
                txt = str(item[1]).strip()
                if txt:
                    lines.append(txt)
    return "\n".join(lines), lines


def _run_winrt_ocr(img: Image.Image) -> Tuple[str, List[str]]:
    if os.name != "nt":
        return "", []
    tmp_path = ""
    try:
        with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as tf:
            tmp_path = tf.name
        img.save(tmp_path, format="PNG")
        ps_script = f"""
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$null = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
$null = [Windows.Globalization.Language,Windows.Foundation,ContentType=WindowsRuntime]
$null = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Foundation,ContentType=WindowsRuntime]
$null = [Windows.Storage.StorageFile,Windows.Foundation,ContentType=WindowsRuntime]

$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {{ $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' }})[0]
Function Await($WinRtTask, $ResultType) {{
    $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
    $netTask = $asTask.Invoke($null, @($WinRtTask))
    $netTask.Wait(-1) | Out-Null
    $netTask.Result
}}

$file = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync('{tmp_path}')) ([Windows.Storage.StorageFile])
$stream = Await ($file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
$decoder = Await ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
$bitmap = Await ($decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
$lang = New-Object Windows.Globalization.Language('en-US')
$engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage($lang)
$res = Await ($engine.RecognizeAsync($bitmap)) ([Windows.Media.Ocr.OcrResult])
$res.Lines | ForEach-Object {{ $_.Text }}
$stream.Dispose()
"""
        proc = subprocess.run(
            ["powershell", "-NoProfile", "-Command", ps_script],
            capture_output=True,
            text=True,
            timeout=15,
        )
        if proc.returncode == 0 and proc.stdout.strip():
            lines = [ln.strip() for ln in proc.stdout.splitlines() if ln.strip()]
            return "\n".join(lines), lines
    except Exception:
        pass
    finally:
        if tmp_path and os.path.exists(tmp_path):
            try:
                os.remove(tmp_path)
            except Exception:
                pass
    return "", []


def recognize_image_data_url(data_url: str) -> Dict[str, Any]:
    img = decode_data_url_to_image(data_url)
    proc_img = preprocess_for_ocr(img)

    text, lines = _run_rapidocr(proc_img)
    engine_used = "rapidocr-local"

    if not text.strip():
        text, lines = _run_winrt_ocr(proc_img)
        if text.strip():
            engine_used = "windows-winrt-ocr"

    return {
        "text": text,
        "lines": lines,
        "engine": engine_used,
        "width": img.width,
        "height": img.height,
    }


def capture_desktop_screen(monitor_index: int = 1) -> Dict[str, Any]:
    import mss
    with mss.mss() as sct:
        monitors = sct.monitors
        idx = monitor_index if 0 < monitor_index < len(monitors) else (1 if len(monitors) > 1 else 0)
        shot = sct.grab(monitors[idx])
        img = Image.frombytes("RGB", shot.size, shot.bgra, "raw", "BGRX")
        # Downscale 4K slightly only if huge so transfer stays snappy
        if img.width > 1920:
            ratio = 1920 / img.width
            img = img.resize((1920, int(img.height * ratio)), Image.Resampling.LANCZOS)
        buf = io.BytesIO()
        img.save(buf, format="PNG", optimize=True)
        b64 = base64.b64encode(buf.getvalue()).decode("ascii")
        return {
            "imageDataUrl": f"data:image/png;base64,{b64}",
            "width": img.width,
            "height": img.height,
        }
