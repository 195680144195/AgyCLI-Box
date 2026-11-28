#!/bin/bash
# AgyCLI Box - Mirror Synchronization Script
# Author: Gemini&msls1441
# Updates BOTH /etc/apt/sources.list.d/ubuntu.sources (deb822 for Ubuntu 24.04)
# and /etc/apt/sources.list, then runs apt-get update.

set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export TMPDIR=/tmp TEMP=/tmp TMP=/tmp

MIRROR_URL="${1:-${AGY_MIRROR_URL:-https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/}}"
SUITE="${AGY_UBUNTU_SUITE:-noble}"

# Strip trailing slash for consistent formatting, then append single slash
MIRROR_URL="${MIRROR_URL%/}/"

echo "[AgyCLI-Mirror] Applying Ubuntu ports mirror: ${MIRROR_URL} (suite: ${SUITE})"

mkdir -p /etc/apt/sources.list.d

# 1. Update deb822 ubuntu.sources (Ubuntu 24.04 LTS standard)
cat > /etc/apt/sources.list.d/ubuntu.sources <<EOF
Types: deb
URIs: ${MIRROR_URL}
Suites: ${SUITE} ${SUITE}-updates ${SUITE}-backports
Components: main restricted universe multiverse
Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg

Types: deb
URIs: ${MIRROR_URL}
Suites: ${SUITE}-security
Components: main restricted universe multiverse
Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg
EOF

# 2. Update legacy /etc/apt/sources.list for compatibility with tools reading it
cat > /etc/apt/sources.list <<EOF
deb ${MIRROR_URL} ${SUITE} main restricted universe multiverse
deb ${MIRROR_URL} ${SUITE}-updates main restricted universe multiverse
deb ${MIRROR_URL} ${SUITE}-backports main restricted universe multiverse
deb ${MIRROR_URL} ${SUITE}-security main restricted universe multiverse
EOF

echo "[AgyCLI-Mirror] Updated /etc/apt/sources.list.d/ubuntu.sources and /etc/apt/sources.list."
echo "[AgyCLI-Mirror] Running apt-get update..."
apt-get update -y
echo "[AgyCLI-Mirror] Mirror sync complete."
