#!/bin/bash
# AgyCLI Box - Extensible Multi-Agent Installer Script
# Supports installing zero, one, or multiple CLI AI Agents inside PRoot Ubuntu 24.04 arm64:
#   - agy    (Google Antigravity CLI)
#   - codex  (OpenAI Codex CLI)
#   - claude (Anthropic Claude Code)
# Driven by AGYCLI_AGENTS="agy,codex,claude" (comma or space separated).

set -uo pipefail

export TMPDIR=/tmp
export TEMP=/tmp
export TMP=/tmp
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export BROWSER=/usr/local/bin/agycli-open-url
export PATH="/root/.local/bin:/root/.claude/local:/root/.npm-global/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${PATH:-}"

log() {
    echo "[AgyCLI-Agents] $*"
}

if [ -f /etc/profile.d/agyclibox_proxy.sh ]; then
    # shellcheck disable=SC1091
    . /etc/profile.d/agyclibox_proxy.sh
fi

RAW_AGENTS="${AGYCLI_AGENTS:-}"
AGENT_LIST="$(echo "$RAW_AGENTS" | tr ',' ' ' | xargs || true)"

if [ -z "$AGENT_LIST" ]; then
    log "No AI agents selected (AGYCLI_AGENTS is empty); skipping agent installation."
    exit 0
fi

mkdir -p /root/.local/bin /usr/local/bin /tmp

# Ensure curl, tar, gzip, and CA certificates exist before fetching agents
if ! command -v curl >/dev/null 2>&1 || ! command -v tar >/dev/null 2>&1 || [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
    log "Ensuring minimal download tools (ca-certificates, curl, tar, gzip)..."
    printf 'APT::Sandbox::User "root";\n' > /etc/apt/apt.conf.d/99agyclibox-proot 2>/dev/null || true
    dpkg --configure -a 2>/dev/null || true
    if [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
        apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false update -y || true
        apt-get -o APT::Sandbox::User=root -o Acquire::https::Verify-Peer=false -o Acquire::https::Verify-Host=false \
            install -y --no-install-recommends ca-certificates curl tar gzip || true
    else
        apt-get update -y || true
        apt-get install -y --no-install-recommends ca-certificates curl tar gzip || true
    fi
    update-ca-certificates --fresh 2>/dev/null || update-ca-certificates 2>/dev/null || true
fi

log "Installing selected agents: $AGENT_LIST"
log "Proxy env: http_proxy=${http_proxy:-<unset>} https_proxy=${https_proxy:-<unset>} all_proxy=${all_proxy:-<unset>}"

install_agent_agy() {
    log "--- [agy] Installing Google Antigravity CLI ---"
    local offline_bin="${AGY_OFFLINE_BIN:-/tmp/agy-offline/agy}"

    if [ -f "$offline_bin" ] && [ -s "$offline_bin" ]; then
        log "[agy] Installing from pre-staged binary ($offline_bin)..."
        cp -f "$offline_bin" /root/.local/bin/agy
        chmod 755 /root/.local/bin/agy
        rm -f "$offline_bin"
    elif [ -f /root/.local/bin/agy ] && [ ! -L /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
        chmod 755 /root/.local/bin/agy
        log "[agy] Already installed at /root/.local/bin/agy"
    elif [ -f /usr/local/bin/agy ] && [ ! -L /usr/local/bin/agy ] && [ -s /usr/local/bin/agy ]; then
        chmod 755 /usr/local/bin/agy
        ln -sf /usr/local/bin/agy /root/.local/bin/agy
        log "[agy] Already installed at /usr/local/bin/agy"
    else
        local gh_url="${AGY_GITHUB_URL:-https://github.com/google-antigravity/antigravity-cli/releases/latest/download/agy_cli_linux_arm64.tar.gz}"
        local tmp_dir
        tmp_dir="$(mktemp -d /tmp/agy-inst.XXXXXX)"
        local tmp_tgz="$tmp_dir/agy.tar.gz"
        local installed=0

        log "[agy] Downloading arm64 binary from GitHub Releases..."
        if curl --retry 3 --retry-delay 2 --connect-timeout 20 -fSL "$gh_url" -o "$tmp_tgz" 2>&1; then
            if tar -xzf "$tmp_tgz" -C "$tmp_dir" 2>&1; then
                local found=""
                for cand in antigravity agy; do
                    found="$(find "$tmp_dir" -type f -name "$cand" | head -n1 || true)"
                    [ -n "$found" ] && [ -s "$found" ] && break
                done
                if [ -z "$found" ]; then
                    found="$(find "$tmp_dir" -type f ! -name 'agy.tar.gz' | head -n1 || true)"
                fi
                if [ -n "$found" ] && [ -s "$found" ]; then
                    cp -f "$found" /root/.local/bin/agy
                    chmod 755 /root/.local/bin/agy
                    installed=1
                fi
            fi
        fi

        if [ "$installed" -ne 1 ]; then
            log "[agy] GitHub binary download failed; trying official installer..."
            local inst_url="${AGY_INSTALL_URL:-https://antigravity.google/cli/install.sh}"
            local inst_sh="$tmp_dir/install.sh"
            if curl --retry 2 --connect-timeout 20 -fsSL "$inst_url" -o "$inst_sh" 2>&1 && bash "$inst_sh" 2>&1; then
                installed=1
            fi
        fi

        rm -rf "$tmp_dir"
    fi

    if [ -f /root/.local/bin/agy ] && [ ! -L /root/.local/bin/agy ] && [ -s /root/.local/bin/agy ]; then
        chmod 755 /root/.local/bin/agy
        ln -sf /root/.local/bin/agy /usr/local/bin/agy
    fi

    if command -v agy >/dev/null 2>&1; then
        log "[agy] Ready: $(command -v agy) ($(agy --version 2>&1 | head -n1 || echo ok))"
        return 0
    fi
    log "[agy] ERROR: Installation failed."
    return 1
}

install_agent_codex() {
    log "--- [codex] Installing OpenAI Codex CLI ---"

    if [ -x /root/.local/bin/codex ] && [ -s /root/.local/bin/codex ]; then
        ln -sf /root/.local/bin/codex /usr/local/bin/codex
        log "[codex] Already installed at /root/.local/bin/codex"
    elif command -v codex >/dev/null 2>&1; then
        log "[codex] Already installed at $(command -v codex)"
    else
        local tmp_dir
        tmp_dir="$(mktemp -d /tmp/codex-inst.XXXXXX)"
        local installed=0

        # Primary: standalone statically linked musl arm64 binary from GitHub Releases (no Node.js required)
        local gh_url="${CODEX_GITHUB_URL:-https://github.com/openai/codex/releases/latest/download/codex-aarch64-unknown-linux-musl.tar.gz}"
        local tmp_tgz="$tmp_dir/codex.tar.gz"
        log "[codex] Downloading arm64 standalone binary from GitHub Releases..."
        if curl --retry 3 --retry-delay 2 --connect-timeout 20 -fSL "$gh_url" -o "$tmp_tgz" 2>&1; then
            if tar -xzf "$tmp_tgz" -C "$tmp_dir" 2>&1; then
                local found=""
                for cand in codex codex-aarch64-unknown-linux-musl; do
                    found="$(find "$tmp_dir" -type f -name "$cand" | head -n1 || true)"
                    [ -n "$found" ] && [ -s "$found" ] && break
                done
                if [ -z "$found" ]; then
                    found="$(find "$tmp_dir" -type f ! -name 'codex.tar.gz' | head -n1 || true)"
                fi
                if [ -n "$found" ] && [ -s "$found" ]; then
                    cp -f "$found" /root/.local/bin/codex
                    chmod 755 /root/.local/bin/codex
                    installed=1
                fi
            fi
        fi

        # Fallback 1: Official standalone installer script
        if [ "$installed" -ne 1 ]; then
            log "[codex] GitHub tarball unavailable; trying official install.sh..."
            local inst_sh="$tmp_dir/codex-install.sh"
            if curl --retry 2 --connect-timeout 20 -fsSL "https://chatgpt.com/codex/install.sh" -o "$inst_sh" 2>&1 && sh "$inst_sh" 2>&1; then
                installed=1
            fi
        fi

        # Fallback 2: npm global package (if Node.js / npm is installed)
        if [ "$installed" -ne 1 ] && command -v npm >/dev/null 2>&1; then
            log "[codex] Trying npm install -g @openai/codex..."
            if npm install -g @openai/codex 2>&1; then
                installed=1
            fi
        fi

        rm -rf "$tmp_dir"
    fi

    if [ -f /root/.local/bin/codex ] && [ ! -L /root/.local/bin/codex ] && [ -s /root/.local/bin/codex ]; then
        chmod 755 /root/.local/bin/codex
        ln -sf /root/.local/bin/codex /usr/local/bin/codex
    fi

    if command -v codex >/dev/null 2>&1; then
        log "[codex] Ready: $(command -v codex) ($(codex --version 2>&1 | head -n1 || echo ok))"
        return 0
    fi
    log "[codex] ERROR: Installation failed. Check proxy/network or switch to Standard profile with npm."
    return 1
}

install_agent_claude() {
    log "--- [claude] Installing Anthropic Claude Code ---"

    if [ -x /root/.local/bin/claude ] && [ -s /root/.local/bin/claude ]; then
        ln -sf /root/.local/bin/claude /usr/local/bin/claude
        log "[claude] Already installed at /root/.local/bin/claude"
    elif [ -x /root/.claude/local/claude ] && [ -s /root/.claude/local/claude ]; then
        ln -sf /root/.claude/local/claude /usr/local/bin/claude
        log "[claude] Already installed at /root/.claude/local/claude"
    elif command -v claude >/dev/null 2>&1; then
        log "[claude] Already installed at $(command -v claude)"
    else
        local tmp_dir
        tmp_dir="$(mktemp -d /tmp/claude-inst.XXXXXX)"
        local installed=0

        # Primary: Official Anthropic native arm64 installer (no Node.js required)
        local inst_sh="$tmp_dir/claude-install.sh"
        log "[claude] Downloading official native installer (https://claude.ai/install.sh)..."
        if curl --retry 3 --retry-delay 2 --connect-timeout 20 -fsSL "https://claude.ai/install.sh" -o "$inst_sh" 2>&1; then
            if bash "$inst_sh" 2>&1; then
                installed=1
            fi
        fi

        # Fallback: npm global package (if Node.js / npm is installed)
        if [ "$installed" -ne 1 ] && command -v npm >/dev/null 2>&1; then
            log "[claude] Native installer failed; trying npm install -g @anthropic-ai/claude-code..."
            if npm install -g @anthropic-ai/claude-code 2>&1; then
                installed=1
            fi
        fi

        rm -rf "$tmp_dir"
    fi

    if [ -f /root/.local/bin/claude ] && [ ! -L /root/.local/bin/claude ] && [ -s /root/.local/bin/claude ]; then
        chmod 755 /root/.local/bin/claude
        ln -sf /root/.local/bin/claude /usr/local/bin/claude
    elif [ -x /root/.claude/local/claude ] && [ -s /root/.claude/local/claude ]; then
        ln -sf /root/.claude/local/claude /usr/local/bin/claude
    fi

    if command -v claude >/dev/null 2>&1; then
        log "[claude] Ready: $(command -v claude) ($(claude --version 2>&1 | head -n1 || echo ok))"
        return 0
    fi
    log "[claude] ERROR: Installation failed. Check proxy/network or switch to Standard profile with npm."
    return 1
}

FAILED_AGENTS=()
SUCCEEDED_AGENTS=()

for agent in $AGENT_LIST; do
    case "$agent" in
        agy)
            if install_agent_agy; then SUCCEEDED_AGENTS+=("agy"); else FAILED_AGENTS+=("agy"); fi
            ;;
        codex)
            if install_agent_codex; then SUCCEEDED_AGENTS+=("codex"); else FAILED_AGENTS+=("codex"); fi
            ;;
        claude)
            if install_agent_claude; then SUCCEEDED_AGENTS+=("claude"); else FAILED_AGENTS+=("claude"); fi
            ;;
        *)
            log "WARN: Unknown agent id '$agent', skipping."
            ;;
    esac
done

log "Agent install summary: succeeded=[${SUCCEEDED_AGENTS[*]:-none}] failed=[${FAILED_AGENTS[*]:-none}]"
if [ "${#FAILED_AGENTS[@]}" -gt 0 ]; then
    exit 1
fi
exit 0
