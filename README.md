# Shield Launcher

A lightweight, custom Android TV launcher built from scratch for Nvidia Shield TV Pro (`minSdk 28`, `targetSdk 34`, full D-pad remote navigation) with an Apple TV 4K-inspired warm glassmorphism design and Lithuanian UI.

## Features

- **Native Animated GIF Background (`ImageDecoder` / `AnimatedImageDrawable`)**
  - Bundles `background.gif` as the default full-screen animated background (`app/src/main/res/raw/background.gif`).
  - Smooth looping with memory-safe target sizing and automatic pause/resume when the launcher moves to/from the background.
  - Top and bottom subtle dark vignette gradients for crisp readability.
  - Switchable in **Nustatymai → Fonas** between **Audros GIF**, **Gryna juoda**, or any image/GIF picked from Shield storage.
- **Minimalist Top Bar**
  - **Left**: Dynamic Lithuanian time-of-day greeting (`Labas rytas` / `Laba diena` / `Labas vakaras` / `Labanakt`), large thin clock, Lithuanian date, and live **Pasvalys** weather icon + temperature via the free Open-Meteo API (no API key required).
  - **Right**: Frosted dark-glass pill buttons for **Atnaujinti** (only visible when a newer GitHub Release exists, with a warm amber glow), live **Wi-Fi / Laidinis** network status, and **Nustatymai**.
- **6-Slot Warm Glass Dock & All Apps Grid**
  - Bottom frosted translucent dark-glass dock bar with 6 wide rounded-rectangle app tiles and a warm golden-amber focus glow; focused app name displays cleanly above the dock.
  - Press **D-pad Down** to scroll smoothly to a grid of all other installed Android TV apps.
- **Remote Control App Management (Hold OK / Menu)**
  - **Perkelti** — interactive reorder mode (`◀ ▶` to swap positions, `OK` to save, `Atgal` to cancel).
  - **Prisegti į pagrindinę juostą / Nuimti nuo juostos** — pin or unpin apps from the 6-slot dock.
  - **Paslėpti** — hide unwanted apps in the launcher UI without touching system files (restore anytime under **Nustatymai → Paslėptos programėlės**).
  - **Ištrinti programėlę** — opens Android's standard `ACTION_DELETE` uninstall dialog for user-installed apps.
- **GitHub Self-Updater & Automated Signed Releases**
  - Checks `releases/latest` on launch; clicking **Atnaujinti** downloads the signed APK and opens the Android package installer directly on Shield TV Pro.
  - `.github/workflows/release-apk.yml` builds with **JDK 17** and **Android SDK 34**, signs with your keystore from GitHub Secrets, verifies with `apksigner`, and publishes to GitHub Releases on `v*` tags or manual trigger.

## Keystore & GitHub Secrets Setup

Generate your release keystore once locally (keep the `.jks` file backed up safely outside the repo):

```powershell
mkdir "$env:USERPROFILE\shield-keystore" -Force
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
  -keystore "$env:USERPROFILE\shield-keystore\shield-launcher-release.jks" `
  -alias shieldlauncher `
  -keyalg RSA -keysize 2048 -validity 10000
```

Copy the Base64-encoded keystore to your clipboard:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\shield-keystore\shield-launcher-release.jks")) | Set-Clipboard
```

Add these 4 repository secrets under **GitHub Repo → Settings → Secrets and variables → Actions → New repository secret**:

| Secret Name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64 string copied above |
| `KEYSTORE_PASSWORD` | Keystore password you chose |
| `KEY_ALIAS` | `shieldlauncher` (or your chosen alias) |
| `KEY_PASSWORD` | Key password you chose (same as keystore password for PKCS12) |
