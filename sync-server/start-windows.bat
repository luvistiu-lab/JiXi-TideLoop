@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ================================================
echo   记汐 TideLoop v1.0.2 多端同步服务与 Web 工作台启动中...
echo ================================================
if not exist ".venv" (
    echo [1/2] 首次运行，正在创建 Python 虚拟环境并安装依赖...
    python -m venv .venv
    .venv\Scripts\pip.exe install -r requirements.txt -i https://pypi.tuna.tsinghua.edu.cn/simple
)
echo [2/2] 启动服务：本机访问 http://localhost:8787
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /i "IPv4"') do (
    echo        手机/平板局域网访问：http://%%a:8787
)
start "" http://localhost:8787
.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8787
pause
