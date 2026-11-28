#!/bin/bash
# AgyCLI Box - Full Provisioning Script
# Author: Gemini&msls1441
# Installs Minimal profile + full developer toolchain + optional extra packages.

set -euo pipefail

export TMPDIR=/tmp TEMP=/tmp TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export PATH="/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

log() {
    echo "[AgyCLI-Full] $*"
}

log "Running minimal provisioning step first..."
if [ -f "${SCRIPT_DIR}/provision_minimal.sh" ]; then
    bash "${SCRIPT_DIR}/provision_minimal.sh"
else
    log "WARN: provision_minimal.sh not found in ${SCRIPT_DIR}, continuing with full package installation."
    apt-get update -y
    apt-get install -y --no-install-recommends ca-certificates curl bash xz-utils gzip tar libstdc++6 locales
fi

DEFAULT_DEV_PACKAGES=(
    git
    openssh-client
    vim
    nano
    tmux
    zsh
    ripgrep
    jq
    htop
    build-essential
)

# Allow caller to override or append packages via AGY_EXTRA_PACKAGES (space-separated)
# or AGY_SELECTED_PACKAGES (if set, replaces DEFAULT_DEV_PACKAGES).
if [ -n "${AGY_SELECTED_PACKAGES:-}" ]; then
    read -r -a TARGET_PACKAGES <<< "${AGY_SELECTED_PACKAGES}"
else
    TARGET_PACKAGES=("${DEFAULT_DEV_PACKAGES[@]}")
fi

if [ -n "${AGY_EXTRA_PACKAGES:-}" ]; then
    read -r -a EXTRA_ARRAY <<< "${AGY_EXTRA_PACKAGES}"
    TARGET_PACKAGES+=("${EXTRA_ARRAY[@]}")
fi

log "Installing developer packages: ${TARGET_PACKAGES[*]}"
apt-get update -y
apt-get install -y --no-install-recommends "${TARGET_PACKAGES[@]}"

# Ensure ~/.zshrc also carries PATH if zsh is installed
if command -v zsh >/dev/null 2>&1; then
    touch /root/.zshrc
    if ! grep -Fq '.local/bin' /root/.zshrc 2>/dev/null; then
        {
            echo ""
            echo "# Added by AgyCLI Box"
            echo 'export PATH="$HOME/.local/bin:/usr/local/bin:$PATH"'
        } >> /root/.zshrc
    fi
fi

log "Cleaning APT cache to save container storage..."
apt-get clean
rm -rf /var/lib/apt/lists/*

log "Full provisioning complete."
