#!/bin/bash
# AgyCLI Box - Unified Container Provisioning Script (2 Profiles + Modular Agents)
# Environment variables:
#   AGYCLI_INSTALL_PROFILE = minimal | standard
#   AGYCLI_AGENTS          = comma-separated list (e.g. "agy,codex,claude" or empty for pure container)

set -euo pipefail

export TMPDIR=/tmp
export TEMP=/tmp
export TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export BROWSER=/usr/local/bin/agycli-open-url
export PATH="/root/.local/bin:/root/.claude/local:/root/.npm-global/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

PROFILE="${AGYCLI_INSTALL_PROFILE:-minimal}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

log() {
    echo "[AgyCLI-Provision:$PROFILE] $*"
}

# ==============================================================================
# Phase 1: Base Container Environment Initialization
# ==============================================================================
log "=== Phase 1: Initializing Ubuntu 24.04 Container ($PROFILE) ==="

mkdir -p /tmp /tmp/.agycli /var/tmp /etc /etc/apt/apt.conf.d /etc/profile.d /root/.local/bin /usr/local/bin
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

if [ "$PROFILE" = "standard" ]; then
    DEPS=(
        ca-certificates
        curl
        bash
        git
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
else
    DEPS=(
        ca-certificates
        curl
        tar
        gzip
    )
fi

dpkg --configure -a || true

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "Bootstrapping ca-certificates and $PROFILE packages on fresh rootfs..."
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
        install -y --no-install-recommends "${DEPS[@]}"
else
    log "Updating APT index and installing $PROFILE packages..."
    apt-get update -y
    apt-get install -y --no-install-recommends "${DEPS[@]}"
fi

dpkg --configure -a
update-ca-certificates --fresh || update-ca-certificates || true

if [ "$PROFILE" = "standard" ] && command -v locale-gen >/dev/null 2>&1; then
    locale-gen en_US.UTF-8 C.UTF-8 || true
fi

# Configure ~/.bashrc and ~/.profile with PATH, BROWSER, and proxy profile sourcing
touch /root/.bashrc /root/.profile
PATH_LINE='export PATH="$HOME/.local/bin:$HOME/.claude/local:$HOME/.npm-global/bin:/usr/local/bin:$PATH"'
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

log "Phase 1 complete ($PROFILE)."

# ==============================================================================
# Phase 2: Optional AI Agent Installation
# ==============================================================================
if [ -n "${AGYCLI_AGENTS:-}" ]; then
    log "=== Phase 2: Installing Selected AI Agents (${AGYCLI_AGENTS}) ==="
    if [ -f "${SCRIPT_DIR}/install_agents.sh" ]; then
        bash "${SCRIPT_DIR}/install_agents.sh"
    else
        log "ERROR: ${SCRIPT_DIR}/install_agents.sh not found."
        exit 1
    fi
else
    log "=== Phase 2: Pure Container Mode (No AI Agents Selected) ==="
fi

log "Container provisioning finished cleanly."
exit 0
