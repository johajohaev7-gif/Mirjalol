@echo off
chcp 65001 >nul
echo === AI-montajchi: bepul asboblarni o'rnatish ===
echo.
where winget >nul 2>nul || (echo winget topilmadi. Microsoft Store'dan "App Installer" ni o'rnating. & pause & exit /b 1)

echo [1/5] FFmpeg...
winget install -e --id Gyan.FFmpeg --accept-source-agreements --accept-package-agreements
echo [2/5] Python...
winget install -e --id Python.Python.3.12 --accept-source-agreements --accept-package-agreements
echo [3/5] Node.js (Remotion va HyperFrames uchun)...
winget install -e --id OpenJS.NodeJS.LTS --accept-source-agreements --accept-package-agreements

echo [4/5] yt-dlp va Whisper...
py -m pip install --upgrade yt-dlp faster-whisper

echo [5/5] Remotion...
cd /d "%~dp0asboblar"
if not exist package.json call npm init -y >nul
call npm install remotion @remotion/cli
cd /d "%~dp0"

echo.
echo Tayyor! Terminalni yopib qayta oching, keyin Claude Code'da shu papkani oching.
pause
