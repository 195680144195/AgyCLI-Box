#!/bin/bash
# AgyCLI Box - Mirror Synchronization Script
# Author: Gemini&msls1441
# Updates /etc/apt/sources.list.d/ubuntu.sources (deb822 for Ubuntu 24.04),
# removes duplicate Ubuntu noble* entries from legacy /etc/apt/sources.list
# while preserving user-added third-party repositories, then runs apt-get update.

set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export TMPDIR=/tmp TEMP=/tmp TMP=/tmp

MIRROR_URL="${1:-${AGY_MIRROR_URL:-https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/}}"
SUITE="${AGY_UBUNTU_SUITE:-noble}"

# Validate URL and suite to prevent APT deb822 stanza injection
if [[ ! "$MIRROR_URL" =~ ^https?://[^[:space:]]+$ ]]; then
    echo "[AgyCLI-Mirror] ERROR: Invalid mirror URL rejected." >&2
    exit 1
fi
if [[ ! "$SUITE" =~ ^[a-z0-9][a-z0-9-]{0,31}$ ]]; then
    echo "[AgyCLI-Mirror] ERROR: Invalid Ubuntu suite rejected." >&2
    exit 1
fi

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

# 2. Deduplicate legacy /etc/apt/sources.list (preserve third-party repos if any)
MIRROR_NO_SLASH="${MIRROR_URL%/}"
if [ -f /etc/apt/sources.list ]; then
    TMP_LIST="$(mktemp /tmp/sources.list.XXXXXX)"
    awk -v suite="$SUITE" -v mirror="$MIRROR_NO_SLASH" '
        /^[[:space:]]*deb(-src)?[[:space:]]+/ {
            line = $0
            sub(/^[[:space:]]*deb(-src)?[[:space:]]+/, "", line)
            if (line ~ /^\[/) {
                sub(/^\[[^]]*\][[:space:]]+/, "", line)
            }
            n = split(line, f, /[[:space:]]+/)
            uri = f[1]
            sub(/\/+$/, "", uri)
            dist = f[2]
            is_ubuntu_dist = (dist == suite || dist == suite "-updates" || dist == suite "-backports" || dist == suite "-security" || dist == suite "-proposed")
            is_ubuntu_uri = (index(uri, "/ubuntu-ports") > 0 || uri == mirror || uri ~ /^https?:\/\/([^\/]*\.)?ubuntu\.com(\/|$)/)
            if (is_ubuntu_dist && is_ubuntu_uri) {
                next
            }
        }
        { print }
    ' /etc/apt/sources.list > "$TMP_LIST"

    if grep -Eq '^[[:space:]]*[^#[:space:]]' "$TMP_LIST"; then
        mv -f "$TMP_LIST" /etc/apt/sources.list
    else
        rm -f "$TMP_LIST"
        cat > /etc/apt/sources.list <<'EOF'
# Ubuntu 24.04 (noble) sources are managed via /etc/apt/sources.list.d/ubuntu.sources by AgyCLI Box.
# Add any third-party APT repositories below if needed.
EOF
    fi
else
    cat > /etc/apt/sources.list <<'EOF'
# Ubuntu 24.04 (noble) sources are managed via /etc/apt/sources.list.d/ubuntu.sources by AgyCLI Box.
# Add any third-party APT repositories below if needed.
EOF
fi

echo "[AgyCLI-Mirror] Updated /etc/apt/sources.list.d/ubuntu.sources and deduplicated /etc/apt/sources.list."
echo "[AgyCLI-Mirror] Running apt-get update..."
apt-get update -y
echo "[AgyCLI-Mirror] Mirror sync complete."
