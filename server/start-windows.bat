@echo off
setlocal enabledelayedexpansion
REM Mirjalol 2.0 serverini Windows'da ishga tushirish (bepul mahalliy AI: Ollama).
cd /d "%~dp0"

REM Python'ni topish: py launcher, keyin python (Microsoft Store "soxta" python emas), keyin standart o'rnatish joylari.
set "PY="
py -3 -c "import sys" >nul 2>nul && set "PY=py -3"
if not defined PY python -c "import sys" >nul 2>nul && set "PY=python"
if not defined PY for %%v in (313 312 311 310) do (
  if not defined PY if exist "%LOCALAPPDATA%\Programs\Python\Python%%v\python.exe" set "PY="%LOCALAPPDATA%\Programs\Python\Python%%v\python.exe""
  if not defined PY if exist "%ProgramFiles%\Python%%v\python.exe" set "PY="%ProgramFiles%\Python%%v\python.exe""
)
if not defined PY (
  echo Python topilmadi. https://www.python.org/downloads/ dan o'rnating
  echo va o'rnatishda "Add python.exe to PATH" belgisini qo'ying.
  pause & exit /b 1
)
echo Python: !PY!

REM Virtual muhit. Oldingi o'rnatish chala qolgan bo'lsa (.ready yo'q) qaytadan o'rnatiladi.
if not exist ".venv\Scripts\python.exe" (
  !PY! -m venv .venv || (echo Virtual muhit yaratilmadi & pause & exit /b 1)
)
if not exist ".venv\.ready" (
  ".venv\Scripts\python.exe" -m pip install --upgrade pip
  ".venv\Scripts\python.exe" -m pip install -r requirements.txt || (echo Kutubxonalar o'rnatilmadi. Internetni tekshiring & pause & exit /b 1)
  echo ok> ".venv\.ready"
)
set "VPY=.venv\Scripts\python.exe"

if "%MIRJALOL_MODEL%"=="" set MIRJALOL_MODEL=qwen3:4b
where ollama >nul 2>nul || (echo Ollama topilmadi: https://ollama.com/download dan o'rnating & pause & exit /b 1)
ollama pull %MIRJALOL_MODEL%
"%VPY%" -m app.cli list-devices | findstr /r "." >nul || "%VPY%" -m app.cli create-device "Telefonim"
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /c:"IPv4"') do (
  set ip=%%a
  echo Telefonda server manzili: http://!ip: =!:8000
)
"%VPY%" -m uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000
pause
