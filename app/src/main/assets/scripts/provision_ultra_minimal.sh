#!/bin/bash
# AgyCLI Box - Ultra-Minimal Provisioning Script (GitHub Direct Binary)
# Author: Gemini&msls1441
# Phase 1: Install ONLY ca-certificates + curl, configure PRoot APT/DNS/PATH/proxy.
# Phase 2: Copy offline/pre-downloaded agy or download arm64 binary directly from GitHub Releases.

set -euo pipefail

export TMPDIR=/tmp
export TEMP=/tmp
export TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export BROWSER=/usr/local/bin/agycli-open-url
export PATH="/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

log() {
    echo "[AgyCLI-UltraMinimal] $*"
}

# ==============================================================================
# Phase 1: Minimal Runtime Initialization (ca-certificates + curl ONLY)
# ==============================================================================
log "=== Phase 1: Initializing Ultra-Minimal Container Environment ==="

mkdir -p /tmp /tmp/.agycli /var/tmp /etc /etc/apt/apt.conf.d /etc/profile.d /root/.local/bin
chmod 1777 /tmp /tmp/.agycli /var/tmp 2>/dev/null || true

printf 'APT::Sandbox::User "root";\n' > /etc/apt/apt.conf.d/99agyclibox-proot

if [ -L /etc/resolv.conf ] && [ ! -e /etc/resolv.conf ]; then
    rm -f /etc/resolv.conf
fi
FIRST_NS="$(grep -m1 '^[[:space:]]*nameserver[[:space:]]' /etc/resolv.conf 2>/dev/null || true)"
if [ ! -s /etc/resolv.conf ] || [ -z "$FIRST_NS" ] || echo "$FIRST_NS" | grep -q '223\.5\.5\.5'; then
    printf "nameserver 8.8.8.8\nnameserver 1.1.1.1\nnameserver 223.5.5.5\n" > /etc/resolv.conf
fi

if [ ! -s /etc/hosts ] || ! grep -q '127.0.0.1' /etc/hosts 2>/dev/null; then
    cat > /etc/hosts <<'EOF'
127.0.0.1 localhost
::1 localhost ip6-localhost ip6-loopback
EOF
fi

dpkg --configure -a || true

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "Bootstrapping ca-certificates and curl on fresh rootfs..."
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
        install -y --no-install-recommends ca-certificates curl
else
    log "Ensuring ca-certificates and curl..."
    apt-get update -y
    apt-get install -y --no-install-recommends ca-certificates curl
fi

dpkg --configure -a
update-ca-certificates --fresh || update-ca-certificates || true

# Configure ~/.bashrc and ~/.profile with PATH, BROWSER, and proxy profile sourcing
touch /root/.bashrc /root/.profile
PATH_LINE='export PATH="$HOME/.local/bin:/usr/local/bin:$PATH"'
BROWSER_LINE='export BROWSER="/usr/local/bin/agycli-open-url"'
PROXY_SOURCE_LINE='[ -f /etc/profile.d/agyclibox_proxy.sh ] && . /etc/profile.d/agyclibox_proxy.sh'

for rc in /root/.bashrc /root/.profile; do
    if ! grep -Fq '.local/bin' "$rc" 2>/dev/null; then
        {
            echo ""
            echo "# Added by AgyCLI Box"
            echo "$PATH_LINE"
        } >> "$rc"
    fi
    if ! grep -Fq 'agycli-open-url' "$rc" 2>/dev/null; then
        echo "$BROWSER_LINE" >> "$rc"
    fi
    if ! grep -Fq 'agyclibox_proxy.sh' "$rc" 2>/dev/null; then
        echo "$PROXY_SOURCE_LINE" >> "$rc"
    fi
done

if [ -f /etc/profile.d/agyclibox_proxy.sh ]; then
    # shellcheck disable=SC1091
    . /etc/profile.d/agyclibox_proxy.sh
fi

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "ERROR: /etc/ssl/certs/ca-certificates.crt is missing or empty."
    exit 1
fi

if ! command -v curl >/dev/null 2>&1; then
    log "ERROR: curl is missing after Phase 1."
    exit 1
fi

# ==============================================================================
# Phase 2: Install agy Binary (Pre-staged / Offline or GitHub Releases Direct)
# ==============================================================================
log "=== Phase 2: Installing agy arm64 Binary ==="
log "Proxy env: http_proxy=${http_proxy:-<unset>} https_proxy=${https_proxy:-<unset>} all_proxy=${all_proxy:-<unset>}"

OFFLINE_AGY_BIN="${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}"
if [ -f "$OFFLINE_AGY_BIN" ] && [ -s "$OFFLINE_AGY_BIN" ]; then
    log "Installing agy from staged binary ($OFFLINE_AGY_BIN)..."
    cp -f "$OFFLINE_AGY_BIN" /root/.local/bin/agy
    chmod 755 /root/.local/bin/agy
    rm -f "$OFFLINE_AGY_BIN"
elif [ -x /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
    log "agy is already installed at /root/.local/bin/agy"
else
    AGY_GITHUB_URL="${AGY_GITHUB_URL:-https://github.com/google-antigravity/antigravity-cli/releases/latest/download/agy_cli_linux_arm64.tar.gz}"
    TMP_DIR="$(mktemp -d /tmp/agy-gh.XXXXXX)"
    TMP_TGZ="$TMP_DIR/agy.tar.gz"
    trap 'rm -rf "$TMP_DIR"' EXIT

    log "Downloading agy from GitHub Releases: $AGY_GITHUB_URL"
    if ! curl --retry 3 --retry-delay 2 --connect-timeout 20 -fSL "$AGY_GITHUB_URL" -o "$TMP_TGZ" 2>&1; then
        log "ERROR: Failed to download agy from $AGY_GITHUB_URL."
        exit 1
    fi

    tar -xzf "$TMP_TGZ" -C "$TMP_DIR"
    EXTRACTED_BIN=""
    for cand in antigravity agy; do
        FOUND="$(find "$TMP_DIR" -type f -name "$cand" | head -n1 || true)"
        if [ -n "$FOUND" ] && [ -s "$FOUND" ]; then
            EXTRACTED_BIN="$FOUND"
            break
        fi
    done

    if [ -z "$EXTRACTED_BIN" ]; then
        EXTRACTED_BIN="$(find "$TMP_DIR" -type f ! -name 'agy.tar.gz' | head -n1 || true)"
    fi

    if [ -z "$EXTRACTED_BIN" ] || [ ! -s "$EXTRACTED_BIN" ]; then
        log "ERROR: No agy binary found inside downloaded tarball."
        exit 1
    fi

    cp -f "$EXTRACTED_BIN" /root/.local/bin/agy
    chmod 755 /root/.local/bin/agy
fi

if [ -x /root/.local/bin/agy ]; then
    ln -sf /root/.local/bin/agy /usr/local/bin/agy
fi

if command -v agy >/dev/null 2>&1; then
    log "Ultra-minimal provisioning complete. agy path: $(command -v agy)"
    agy --version 2>&1 || true
    exit 0
else
    log "ERROR: agy binary is missing after ultra-minimal provisioning."
    exit 1
fi
