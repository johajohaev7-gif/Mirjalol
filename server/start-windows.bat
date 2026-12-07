@echo off
setlocal enabledelayedexpansion
REM Mirjalol 2.0 serverini Windows'da ishga tushirish (bepul mahalliy AI: Ollama).
cd /d %~dp0
if not exist .venv (
  py -3 -m venv .venv || (echo Python topilmadi: https://www.python.org/downloads/ dan o'rnating & pause & exit /b 1)
  call .venv\Scripts\activate && pip install -r requirements.txt
) else (
  call .venv\Scripts\activate
)
if "%MIRJALOL_MODEL%"=="" set MIRJALOL_MODEL=qwen3:8b
where ollama >nul 2>nul || (echo Ollama topilmadi: https://ollama.com/download dan o'rnating & pause & exit /b 1)
ollama pull %MIRJALOL_MODEL%
python -m app.cli list-devices | findstr /r "." >nul || python -m app.cli create-device "Telefonim"
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /c:"IPv4"') do (
  set ip=%%a
  echo Telefonda server manzili: http://!ip: =!:8000
)
uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000
