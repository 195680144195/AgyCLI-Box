# AgyCLI Box

> **Package:** `com.msls1441.agyclibox`  
> **Version:** `1.0.14` (`versionCode = 15`)  
> **Author:** `Gemini&msls1441`  
> **License:** GNU General Public License v3.0 (`GPL-3.0`)  
> **Target:** Android (`compileSdk = 37.2`, `minSdk = 26`, `targetSdk = 35`, `arm64-v8a`)

AgyCLI Box is a HyperOS-styled (Miuix + Liquid Glass) Android PRoot Ubuntu 24.04 LTS (`arm64`) container runtime and interactive terminal built for running **Google Antigravity CLI (`agy`)** smoothly on Android devices without root.

## Core Features

- **Multi-Container PRoot Ubuntu 24.04 LTS (`arm64`) & Cloning**
  - Isolated per-container rootfs under `filesDir/containers/<id>/rootfs` with full 16 KB ELF page-size alignment.
  - Symlink-safe container cloning (**克隆容器**) and main container switching directly from **设置 → 容器管理**.
  - Automatic PRoot compatibility baseline on container start/repair: injects `SHELL`, `LOGNAME`, `/dev/fd` + `/dev/shm` mounts, `/etc/group` Android GID mappings, and disables incompatible nested kernel namespaces (`enableTerminalSandbox: false`) in `/root/.gemini/antigravity-cli/settings.json` so `agy` executes shell tools reliably inside PRoot.
- **Touchscreen-Friendly Interactive Terminal**
  - Built on Termux `terminal-view` (`v0.118.0`) with bundled `DejaVuSansMono.ttf` typography, damped pixel-domain `OverScroller` touch drag/fling physics, 4000-line scrollback, pinch-to-zoom, and TUI/alternate-screen scrolling.
  - Left slide-out terminal sidebar drawer (`终端工作台`), fullscreen toggle, expandable 2×9/2×8 extra-keys bar (`Enter` / `ESC` / `TAB` / `CTRL` / `ALT` / arrows / `PgUp` / `PgDn` / scroll lock / IME mode), Chinese IME input bar, and layout-phase IME upward panning without resizing the PTY.
  - Seamless Google OAuth browser login via `/usr/local/bin/agycli-open-url` IPC bridge and detected URL picker.
- **Multi-Shared-Directory Bind Mounts & Built-in File Browser**
  - Default host-to-guest shared directory: `/storage/emulated/0/Download/agycli -> /root/agycli`.
  - Add, edit, toggle, and remove custom directory bind mounts per container, plus a built-in container file browser for inspecting, importing, and exporting files.
- **Flexible Package Profiles & GitHub Direct-Binary Install**
  - **极简直装 (GitHub 二进制):** Installs only `ca-certificates` + `curl` and fetches the `agy_cli_linux_arm64.tar.gz` binary directly from `google-antigravity/antigravity-cli` GitHub Releases.
  - **精简安装 (Minimal):** Core dependencies, Node.js, Python 3, and `agy`.
  - **完整安装 (Full):** Minimal + developer toolchain (`git`, `openssh-client`, `vim`, `nano`, `python3`, `python3-pip`, `nodejs`, `npm`, `tmux`, `zsh`, `ripgrep`, `jq`, `htop`, `build-essential`).
- **Chinese Mirrors, Network Proxy & Offline Fallback**
  - Online Ubuntu 24.04 `arm64` rootfs download with TUNA, USTC, Aliyun, Huawei, Ubuntu Official, or Custom mirror, bidirectional APT mirror sync, Clash / HTTP / SOCKS5 proxy presets + connectivity tester, and offline `.tar.gz` / `.tar.xz` / `.zip` import.
- **HyperOS Miuix UI & Background Keep-Alive**
  - Miuix (`top.yukonga.miuix.kmp`) UI with Liquid Glass floating capsule bottom bar (`终端`, `容器`, `设置`).
  - 5-step onboarding covering `MANAGE_EXTERNAL_STORAGE`, battery optimization & HyperOS AutoStart, and Android 12+ Phantom Process Killer (`关闭子进程限制`).
  - `ContainerKeepAliveService` foreground service with optional WakeLock / WifiLock.

## Build Requirements

- **JDK:** 17
- **Gradle:** 9.6.0 (via `./gradlew`)
- **AGP / Kotlin:** AGP 9.4.0 / Kotlin 2.4.21
- **Android SDK:** Compile SDK 37.2 (`targetSdk = 35`, `minSdk = 26`, `arm64-v8a`)

```bash
./gradlew testDebugUnitTest assembleRelease
```

## License / 开源协议

This personal project by **msls1441** is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).

- Any redistribution or derivative work (including commercial distribution or SaaS/binary repackaging containing code from this repository) **must remain open-source under GPL-3.0** with complete corresponding source code and copyright notices intact.
- **Open-Source Attributions:**
  - [Termux `terminal-view`](https://github.com/termux/termux-app) — GPL-3.0
  - [PRoot](https://proot-me.github.io/) — GPL-2.0-or-later
  - [talloc](https://talloc.samba.org/) — LGPL-3.0-or-later
  - [Miuix](https://github.com/compose-miuix/miuix) — Apache-2.0
  - [DejaVu Sans Mono](https://dejavu-fonts.github.io/) — Bitstream Vera / Public Domain

## Credits

Designed and built by **Gemini&msls1441**.
