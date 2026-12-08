@echo off
setlocal enabledelayedexpansion
REM Mirjalol 2.0 serverini Windows'da ishga tushirish (bepul mahalliy AI: Ollama).
cd /d "%~dp0"

REM Server o'z oynasida, QuickEdit o'chiq holda ishlaydi: oynani sichqoncha bilan bossangiz
REM Windows "Select" rejimiga o'tib serverni to'xtatib qo'ymaydi (telefonda SocketTimeoutException).
if /i not "%~1"=="run" (
  reg add "HKCU\Console\Mirjalol server" /v QuickEdit /t REG_DWORD /d 0 /f >nul 2>nul
  start "Mirjalol server" cmd /k ""%~f0" run"
  exit /b
)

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

REM .env faylidagi sozlamalar (masalan, Gemini tez rejimi). Kalitlar faqat shu faylda, git'ga kirmaydi.
if exist ".env" for /f "usebackq eol=# tokens=1,* delims==" %%a in (".env") do if not "%%b"=="" if not defined %%a set "%%a=%%b"
if "%MIRJALOL_LLM_PROVIDER%"=="" set MIRJALOL_LLM_PROVIDER=ollama
if /i "%MIRJALOL_LLM_PROVIDER%"=="ollama" (
  if "%MIRJALOL_MODEL%"=="" set MIRJALOL_MODEL=qwen3:4b-instruct-2507-q4_K_M
  where ollama >nul 2>nul || (echo Ollama topilmadi: https://ollama.com/download dan o'rnating & pause & exit /b 1)
  ollama pull !MIRJALOL_MODEL!
)
echo AI: %MIRJALOL_LLM_PROVIDER% / !MIRJALOL_MODEL!
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /c:"IPv4"') do (
  set ip=%%a
  echo Telefonda server manzili: http://!ip: =!:8000
)
echo.
"%VPY%" -m app.cli pair
echo Yangi kod kerak bo'lsa serverni qayta ishga tushiring.
echo.
"%VPY%" -m uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000
pause
