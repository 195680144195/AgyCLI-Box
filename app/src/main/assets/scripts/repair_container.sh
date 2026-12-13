#!/bin/bash
# AgyCLI Box - One-Click Repair Script (Strict 2-Phase Init-Before-Agy)
# Author: Gemini&msls1441
# Phase 1: Repair DNS, hosts, permissions, APT sandbox/CA certs, Minimal runtime deps, PATH & proxy profile.
# Phase 2: Pre-flight check, then verify/re-link or install Google Antigravity CLI (agy).
# Never deletes user data or shared mounts.

set -uo pipefail

export TMPDIR=/tmp
export TEMP=/tmp
export TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export BROWSER=/usr/local/bin/agycli-open-url
export PATH="/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

log() {
    echo "[AgyCLI-Repair] $*"
}

# ==============================================================================
# Phase 1: Repair & Initialize Container Environment FIRST
# ==============================================================================
log "=== Phase 1: Repairing Container Environment ==="

log "Step 1/6: Checking /tmp, /etc/resolv.conf, and APT sandbox config..."
mkdir -p /tmp /tmp/.agycli /var/tmp /etc /etc/apt/apt.conf.d /etc/profile.d /var/cache/apt/archives/partial /var/lib/apt/lists/partial /root/.local/bin
chmod 1777 /tmp /tmp/.agycli /var/tmp 2>/dev/null || true
chmod 755 /root /root/.local /root/.local/bin 2>/dev/null || true
printf 'APT::Sandbox::User "root";\n' > /etc/apt/apt.conf.d/99agyclibox-proot

if [ -L /etc/resolv.conf ] && [ ! -e /etc/resolv.conf ]; then
    rm -f /etc/resolv.conf
fi
FIRST_NS="$(grep -m1 '^[[:space:]]*nameserver[[:space:]]' /etc/resolv.conf 2>/dev/null || true)"
if [ ! -s /etc/resolv.conf ] || [ -z "$FIRST_NS" ] || echo "$FIRST_NS" | grep -q '223\.5\.5\.5'; then
    printf "nameserver 8.8.8.8\nnameserver 1.1.1.1\nnameserver 223.5.5.5\n" > /etc/resolv.conf
    log "Configured /etc/resolv.conf with 8.8.8.8 / 1.1.1.1 primary DNS."
else
    log "/etc/resolv.conf OK."
fi

log "Step 2/6: Checking /etc/hosts..."
if [ ! -s /etc/hosts ] || ! grep -q '127.0.0.1' /etc/hosts 2>/dev/null; then
    cat > /etc/hosts <<'EOF'
127.0.0.1 localhost
::1 localhost ip6-localhost ip6-loopback
EOF
    log "Restored /etc/hosts."
else
    log "/etc/hosts OK."
fi

log "Step 3/6: Clearing stale dpkg/apt locks..."
rm -f /var/lib/dpkg/lock /var/lib/dpkg/lock-frontend /var/lib/apt/lists/lock /var/cache/apt/archives/lock 2>/dev/null || true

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

log "Step 4/6: Repairing dpkg, CA certificates, and Minimal dependencies..."
dpkg --configure -a || log "WARN: dpkg --configure -a reported non-zero status"

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "Missing /etc/ssl/certs/ca-certificates.crt; bootstrapping TLS CA bundle and Minimal packages..."
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y \
        || log "WARN: bootstrap apt-get update reported non-zero status"
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
        install -y --no-install-recommends "${MINIMAL_DEPS[@]}" \
        || log "WARN: bootstrap package install reported non-zero status"
else
    apt-get update -y || log "WARN: apt-get update reported non-zero status"
    apt-get install -y --no-install-recommends "${MINIMAL_DEPS[@]}" \
        || log "WARN: minimal package install reported non-zero status"
fi

dpkg --configure -a || log "WARN: post-install dpkg --configure -a reported non-zero status"
apt-get -f install -y || log "WARN: apt-get -f install reported non-zero status"
update-ca-certificates --fresh || update-ca-certificates || true
if command -v locale-gen >/dev/null 2>&1; then
    locale-gen en_US.UTF-8 C.UTF-8 || true
fi

log "Step 5/6: Verifying ~/.bashrc and ~/.profile PATH & proxy profile..."
touch /root/.bashrc /root/.profile
PATH_LINE='export PATH="$HOME/.local/bin:/usr/local/bin:$PATH"'
BROWSER_LINE='export BROWSER="/usr/local/bin/agycli-open-url"'
PROXY_SOURCE_LINE='[ -f /etc/profile.d/agyclibox_proxy.sh ] && . /etc/profile.d/agyclibox_proxy.sh'

for rc in /root/.bashrc /root/.profile; do
    if ! grep -Fq '.local/bin' "$rc" 2>/dev/null; then
        {
            echo ""
            echo "# Added by AgyCLI Box Repair"
            echo "$PATH_LINE"
        } >> "$rc"
        log "Appended PATH to $rc."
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

log "Pre-Flight Check before Phase 2..."
if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "ERROR: Pre-Flight Check failed — /etc/ssl/certs/ca-certificates.crt is missing or empty."
    exit 1
fi
for cmd in curl uname ldd grep sed sha512sum cut tar gzip node python3; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        log "WARN: Pre-Flight Check missing command '$cmd'."
    fi
done
log "Pre-Flight Versions: node=$(node -v 2>/dev/null || echo missing), npm=$(npm -v 2>/dev/null || echo missing), python3=$(python3 --version 2>/dev/null || echo missing), curl=$(curl --version 2>/dev/null | head -n1 || echo missing)"

# ==============================================================================
# Phase 2: Verify or Install Google Antigravity CLI (agy)
# ==============================================================================
log "=== Phase 2 (Step 6/6): Verifying Google Antigravity CLI (agy) ==="
log "Proxy env: http_proxy=${http_proxy:-<unset>} https_proxy=${https_proxy:-<unset>} all_proxy=${all_proxy:-<unset>}"

if [ -f /root/.local/bin/agy ] && [ ! -L /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
    chmod 755 /root/.local/bin/agy
    ln -sf /root/.local/bin/agy /usr/local/bin/agy
    log "Verified /root/.local/bin/agy and linked /usr/local/bin/agy."
elif [ -f /usr/local/bin/agy ] && [ ! -L /usr/local/bin/agy ] && [ -s /usr/local/bin/agy ]; then
    chmod 755 /usr/local/bin/agy
    ln -sf /usr/local/bin/agy /root/.local/bin/agy
    log "Verified /usr/local/bin/agy and linked /root/.local/bin/agy."
elif [ -x /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
    log "Verified existing symlinked /root/.local/bin/agy."
elif [ -x /usr/local/bin/agy ] && [ -s /usr/local/bin/agy ]; then
    log "Verified existing symlinked /usr/local/bin/agy."
elif [ -f "${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}" ] && [ -s "${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}" ]; then
    cp -f "${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}" /root/.local/bin/agy
    chmod 755 /root/.local/bin/agy
    ln -sf /root/.local/bin/agy /usr/local/bin/agy
    log "Restored agy from offline binary."
else
    log "agy binary not found; installing via official installer..."
    AGY_INSTALL_URL="${AGY_INSTALL_URL:-https://antigravity.google/cli/install.sh}"
    INSTALL_SCRIPT_TMP="$(mktemp /tmp/agy-repair-install.XXXXXX.sh)"
    if curl -fsSL "$AGY_INSTALL_URL" -o "$INSTALL_SCRIPT_TMP" 2>&1; then
        if bash "$INSTALL_SCRIPT_TMP" 2>&1; then
            [ -x /root/.local/bin/agy ] && ln -sf /root/.local/bin/agy /usr/local/bin/agy
            log "Installed agy successfully."
        else
            log "ERROR: Official agy installer script failed."
        fi
    else
        log "ERROR: Unable to download agy installer from $AGY_INSTALL_URL. Check network/VPN/Clash proxy or use offline package."
    fi
    rm -f "$INSTALL_SCRIPT_TMP"
fi

if command -v agy >/dev/null 2>&1; then
    log "Repair completed successfully. agy: $(command -v agy)"
    agy --version 2>&1 || true
    exit 0
else
    log "Repair completed with warnings: agy executable is still missing."
    exit 2
fi
