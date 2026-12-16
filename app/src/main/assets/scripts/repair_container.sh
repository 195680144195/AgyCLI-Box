#!/bin/bash
# AgyCLI Box - One-Click Repair Script (Profile- & Agent-Aware)
# Phase 1: Repair DNS, hosts, permissions, APT sandbox/CA certs, profile deps, PATH & proxy profile.
# Phase 2: Verify or install ONLY the agents configured in AGYCLI_AGENTS (never forces agy on pure containers).
# Never deletes user data or shared mounts.

set -uo pipefail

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
    echo "[AgyCLI-Repair] $*"
}

# ==============================================================================
# Phase 1: Repair Container Environment
# ==============================================================================
log "=== Phase 1: Repairing Container Environment ($PROFILE) ==="

log "Step 1/5: Checking /tmp, /etc/resolv.conf, and APT sandbox config..."
mkdir -p /tmp /tmp/.agycli /tmp/.agycli/req /var/tmp /etc /etc/apt/apt.conf.d /etc/profile.d /var/cache/apt/archives/partial /var/lib/apt/lists/partial /root/.local/bin /usr/local/bin
chmod 1777 /tmp /tmp/.agycli /tmp/.agycli/req /var/tmp 2>/dev/null || true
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

log "Step 2/5: Checking /etc/hosts & clearing stale dpkg/apt locks..."
if [ ! -s /etc/hosts ] || ! grep -q '127.0.0.1' /etc/hosts 2>/dev/null; then
    cat > /etc/hosts <<'EOF'
127.0.0.1 localhost
::1 localhost ip6-localhost ip6-loopback
EOF
    log "Restored /etc/hosts."
fi
rm -f /var/lib/dpkg/lock /var/lib/dpkg/lock-frontend /var/lib/apt/lists/lock /var/cache/apt/archives/lock 2>/dev/null || true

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
        tzdata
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
        tzdata
    )
fi

log "Step 3/5: Repairing dpkg, CA certificates, and $PROFILE packages..."
dpkg --configure -a || log "WARN: dpkg --configure -a reported non-zero status"

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y \
        || log "WARN: bootstrap apt-get update reported non-zero status"
    apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
        install -y --no-install-recommends "${DEPS[@]}" \
        || log "WARN: bootstrap package install reported non-zero status"
else
    apt-get update -y || log "WARN: apt-get update reported non-zero status"
    apt-get install -y --no-install-recommends "${DEPS[@]}" \
        || log "WARN: package install reported non-zero status"
fi

dpkg --configure -a || log "WARN: post-install dpkg --configure -a reported non-zero status"
apt-get -f install -y || log "WARN: apt-get -f install reported non-zero status"
update-ca-certificates --fresh || update-ca-certificates || true

HOST_TZ=""
if [ -s /etc/timezone ]; then
    HOST_TZ="$(head -n 1 /etc/timezone | tr -d '[:space:]')"
elif [ -n "${TZ:-}" ] && [ -f "/usr/share/zoneinfo/${TZ}" ]; then
    HOST_TZ="${TZ}"
fi
if [ -n "$HOST_TZ" ] && [ -f "/usr/share/zoneinfo/${HOST_TZ}" ]; then
    printf '%s\n' "$HOST_TZ" > /etc/timezone
    ln -snf "/usr/share/zoneinfo/${HOST_TZ}" /etc/localtime
fi

if [ "$PROFILE" = "standard" ] && command -v locale-gen >/dev/null 2>&1; then
    locale-gen en_US.UTF-8 C.UTF-8 || true
fi

log "Step 4/5: Verifying idempotent /etc/profile.d/agyclibox_env.sh & ~/.bashrc..."
cat > /etc/profile.d/agyclibox_env.sh <<'EOF'
# Managed by AgyCLI Box (idempotent environment setup)
_agyclibox_prepend_path() {
    case ":${PATH:-}:" in
        *":$1:"*) ;;
        *) PATH="$1${PATH:+:$PATH}" ;;
    esac
}
_agyclibox_prepend_path "/usr/local/bin"
_agyclibox_prepend_path "$HOME/.npm-global/bin"
_agyclibox_prepend_path "$HOME/.claude/local"
_agyclibox_prepend_path "$HOME/.local/bin"
export PATH
unset -f _agyclibox_prepend_path

export BROWSER="${BROWSER:-/usr/local/bin/agycli-open-url}"
_AGYCLIBOX_ENV_LOADED=1
EOF
chmod 644 /etc/profile.d/agyclibox_env.sh

touch /root/.bashrc
if ! grep -Fq '# >>> AgyCLI Box managed env >>>' /root/.bashrc 2>/dev/null; then
    cat >> /root/.bashrc <<'EOF'

# >>> AgyCLI Box managed env >>>
if [ -z "${_AGYCLIBOX_ENV_LOADED:-}" ]; then
    _AGYCLIBOX_ENV_LOADED=1
    [ -f /etc/profile.d/agyclibox_env.sh ] && . /etc/profile.d/agyclibox_env.sh
    [ -f /etc/profile.d/agyclibox_proxy.sh ] && . /etc/profile.d/agyclibox_proxy.sh
fi
# <<< AgyCLI Box managed env <<<
EOF
fi

if [ -f /etc/profile.d/agyclibox_proxy.sh ]; then
    # shellcheck disable=SC1091
    . /etc/profile.d/agyclibox_proxy.sh
fi

if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "ERROR: /etc/ssl/certs/ca-certificates.crt is missing or empty."
    exit 1
fi

# ==============================================================================
# Phase 2: Verify / Repair Selected Agents (if any)
# ==============================================================================
log "Step 5/5: Checking selected AI agents (${AGYCLI_AGENTS:-none})..."
if [ -n "${AGYCLI_AGENTS:-}" ]; then
    if [ -f "${SCRIPT_DIR}/install_agents.sh" ]; then
        if bash "${SCRIPT_DIR}/install_agents.sh"; then
            log "Repair completed successfully with all selected agents ready."
            exit 0
        else
            log "Repair completed with warnings: one or more agents could not be installed."
            exit 2
        fi
    fi
fi

log "Repair completed successfully."
exit 0
