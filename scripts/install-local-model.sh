#!/usr/bin/env bash
# Install the experimental Mobile Actions model into an already installed debug build.
set -euo pipefail
serial=${1:?Pass one connected ADB serial}
model=${XDG_CACHE_HOME:-$HOME/.cache}/intent-ai/mobile.litertlm
sha=92109695f911d1872fa8ae07c1e3ff0ed70f2c3d1690d410ec6db8587c2ab409
url=https://huggingface.co/litert-community/functiongemma-mobile-actions_q8_ekv1024.litertlm/resolve/main/mobile-actions_q8_ekv1024.litertlm
device() { adb -s "$serial" "$@"; }
device shell run-as com.intentlauncher.app mkdir -p no_backup
mkdir -p "$(dirname "$model")"
if [[ ! -f "$model" || $(sha256sum "$model" | cut -d' ' -f1) != "$sha" ]]; then
    curl -fsSL --retry 3 "$url" -o "$model.part"
    echo "$sha  $model.part" | sha256sum -c -
    mv "$model.part" "$model"
fi
device shell -T "run-as com.intentlauncher.app sh -c 'umask 077; cat > no_backup/functiongemma.part'" < "$model"
device shell run-as com.intentlauncher.app sha256sum no_backup/functiongemma.part | grep -q "^$sha "
device shell run-as com.intentlauncher.app mv no_backup/functiongemma.part no_backup/mobile-actions.litertlm
echo "Verified model installed. Reopen Intent Launcher to use offline mode."
