#!/usr/bin/env bash
# AI-montajchi: bepul asboblarni o'rnatish (macOS / Linux)
set -e
echo "=== AI-montajchi: bepul asboblarni o'rnatish ==="

if [[ "$(uname)" == "Darwin" ]]; then
  command -v brew >/dev/null || /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
  brew install ffmpeg python node
else
  sudo apt-get update && sudo apt-get install -y ffmpeg python3-pip nodejs npm
fi

python3 -m pip install --upgrade --user yt-dlp faster-whisper
cd "$(dirname "$0")/asboblar"
[ -f package.json ] || npm init -y >/dev/null
npm install remotion @remotion/cli

echo "Tayyor! Claude Code'da shu papkani oching."
