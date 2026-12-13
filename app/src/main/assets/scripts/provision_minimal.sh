#!/bin/bash
# AgyCLI Box - Minimal Provisioning Script (Strict 2-Phase Init-Before-Agy)
# Author: Gemini&msls1441
# Phase 1: Initialize container environment, TLS certs, Node.js, Python 3 & runtime deps.
# Phase 2: Pre-flight verify Phase 1, then install Google Antigravity CLI (agy).

set -euo pipefail

export TMPDIR=/tmp
export TEMP=/tmp
export TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export BROWSER=/usr/local/bin/agycli-open-url
export PATH="/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

log() {
    echo "[AgyCLI-Minimal] $*"
}

# ==============================================================================
# Phase 1: Initialize Container Environment FIRST
# ==============================================================================
log "=== Phase 1: Initializing Container Environment ==="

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

MINIMAL_DEPS=(
    ca-certificates
    curl
    bash
    coreutils
    grep
    sed
    tar
    gzip
    xz-utils
    libc-bin
    libstdc++6
    locales
    python3
    python3-pip
    nodejs
    npm
)

dpkg --configure -a || true

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "Bootstrapping ca-certificates on fresh rootfs (TLS peer check temporarily relaxed)..."
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
        install -y --no-install-recommends "${MINIMAL_DEPS[@]}"
else
    log "Updating APT package index..."
    apt-get update -y
    log "Installing Minimal runtime deps, Node.js, and Python 3..."
    apt-get install -y --no-install-recommends "${MINIMAL_DEPS[@]}"
fi

dpkg --configure -a
update-ca-certificates --fresh || update-ca-certificates || true

if command -v locale-gen >/dev/null 2>&1; then
    locale-gen en_US.UTF-8 C.UTF-8 || true
fi

# Configure ~/.bashrc and ~/.profile with PATH and proxy profile sourcing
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

# Pre-Flight Check before Phase 2
log "Running Phase 1 Pre-Flight Check..."
if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "ERROR: Pre-Flight Check failed — /etc/ssl/certs/ca-certificates.crt is missing or empty."
    exit 1
fi

for cmd in curl uname ldd grep sed sha512sum cut tar gzip node python3; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        log "ERROR: Pre-Flight Check failed — required command '$cmd' not found."
        exit 1
    fi
done

log "Pre-Flight Versions: node=$(node -v 2>/dev/null || echo unknown), npm=$(npm -v 2>/dev/null || echo unknown), python3=$(python3 --version 2>/dev/null || echo unknown), curl=$(curl --version 2>/dev/null | head -n1 || echo unknown)"

# ==============================================================================
# Phase 2: Install Google Antigravity CLI (agy) AFTER Phase 1 succeeds
# ==============================================================================
log "=== Phase 2: Installing Google Antigravity CLI (agy) ==="
log "Proxy env: http_proxy=${http_proxy:-<unset>} https_proxy=${https_proxy:-<unset>} all_proxy=${all_proxy:-<unset>}"

OFFLINE_AGY_BIN="${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}"
if [ -f "$OFFLINE_AGY_BIN" ] && [ -s "$OFFLINE_AGY_BIN" ]; then
    log "Installing agy from offline package..."
    cp -f "$OFFLINE_AGY_BIN" /root/.local/bin/agy
    chmod 755 /root/.local/bin/agy
elif [ -x /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
    log "agy is already installed at /root/.local/bin/agy"
elif command -v agy >/dev/null 2>&1; then
    log "agy is already installed at $(command -v agy)"
else
    log "Downloading and installing agy from official installer..."
    AGY_INSTALL_URL="${AGY_INSTALL_URL:-https://antigravity.google/cli/install.sh}"
    INSTALL_SCRIPT_TMP="$(mktemp /tmp/agy-install.XXXXXX.sh)"
    trap 'rm -f "$INSTALL_SCRIPT_TMP"' EXIT
    if curl -fsSL "$AGY_INSTALL_URL" -o "$INSTALL_SCRIPT_TMP" 2>&1; then
        if bash "$INSTALL_SCRIPT_TMP" 2>&1; then
            log "agy installed via official installer."
        else
            log "ERROR: Official agy installer script exited with failure."
            exit 1
        fi
    else
        log "ERROR: Failed to download agy installer from $AGY_INSTALL_URL."
        log "Check VPN / Clash proxy settings in Settings -> 网络代理, or import an offline package."
        exit 1
    fi
fi

if [ -x /root/.local/bin/agy ]; then
    ln -sf /root/.local/bin/agy /usr/local/bin/agy
fi

if command -v agy >/dev/null 2>&1; then
    log "Minimal provisioning complete. agy path: $(command -v agy)"
    agy --version 2>&1 || true
else
    log "ERROR: Minimal provisioning finished, but agy binary is not in PATH."
    exit 1
fi
