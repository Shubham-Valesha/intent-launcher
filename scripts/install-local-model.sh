#!/usr/bin/env bash
# Install the Qwen3 0.6B model into an already installed debug build.
set -euo pipefail
serial=${1:?Pass one connected ADB serial}
model=${XDG_CACHE_HOME:-$HOME/.cache}/intent-ai/qwen3-0.6b.litertlm
sha=bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0
url=https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm
device() { adb -s "$serial" "$@"; }
device shell run-as com.intentlauncher.app mkdir -p no_backup
mkdir -p "$(dirname "$model")"
if [[ ! -f "$model" || $(sha256sum "$model" | cut -d' ' -f1) != "$sha" ]]; then
    curl -fsSL --retry 3 "$url" -o "$model.part"
    echo "$sha  $model.part" | sha256sum -c -
    mv "$model.part" "$model"
fi
device shell -T "run-as com.intentlauncher.app sh -c 'umask 077; cat > no_backup/qwen3-0.6b.part'" < "$model"
device shell run-as com.intentlauncher.app sha256sum no_backup/qwen3-0.6b.part | grep -q "^$sha "
device shell run-as com.intentlauncher.app mv no_backup/qwen3-0.6b.part no_backup/qwen3-0.6b.litertlm
echo "Verified model installed. Reopen Intent Launcher to use offline mode."
