<p align="center">
  <img src="chrome/app/theme/chromium/product_logo_256.png" alt="BernChrome logo" width="128" height="128" />
</p>

<h1 align="center">BernChrome</h1>

<p align="center">
  A Chromium-based Android browser (currently based on Chromium <strong>160.0.8195.92</strong>) focused on full <strong>WebExtensions support (including Manifest V2)</strong>, clean privacy defaults, and practical mobile UI/UX options.
</p>

<p align="center">
  <a href="https://github.com/Zerogoki00/BernChrome/releases/latest"><strong>Download Latest Release APK</strong></a>
</p>

## Download & Installation

1. Open the **[Releases](https://github.com/Zerogoki00/BernChrome/releases/latest)** page and download the latest `BernChrome-<version>-r<N>-arm64-v8a.apk` asset.
2. On your Android device (Android 10+ / `arm64-v8a`), tap the downloaded APK and allow installing apps from your file manager or browser when prompted.
3. BernChrome uses its own package ID (`org.bernchrome.browser`), so it installs cleanly alongside stock Chrome or other browsers. Newer BernChrome releases can be installed directly over older ones without losing your data or extensions.
4. *(Optional)* Verify the APK SHA-256 checksum and signing certificate fingerprint listed in the release notes.

## Features

- **Android WebExtensions (Manifest V2 & V3):**
  - Built on Chromium's native Android extensions engine (`is_desktop_android = true`) with full phone toolbar support (`ToolbarPhone`) and the Extensions app menu.
  - **Manifest V2 support restored:** MV2 extensions (including `webRequestBlocking`, background pages/scripts, `browser_action`/`page_action`, e.g. uBlock Origin) can be installed, enabled, and used without deprecation blocking.
  - **Off-store `.crx` & `.zip` sideloading:** Direct off-store `.crx` downloads trigger the native install confirmation dialog, and Developer Mode on `chrome://extensions` includes a **Load .crx / .zip** picker alongside **Load unpacked**.
  - **Pinned toolbar icons & mobile-friendly `chrome://extensions`:** Pinned extension icons appear right next to the address bar on phones, and `chrome://extensions` is adapted for smooth touch scrolling and narrow mobile viewports.
- **Built-in Proxy Settings (`Settings > Proxy`):**
  - **Live mode switching without restarting:** Choose between **System** (Android system proxy), **Direct** (bypass system proxy), and **Custom**.
  - **Supported protocols & PAC:** **HTTP**, **HTTPS**, **SOCKS4**, **SOCKS5**, and **PAC script (URL)** (`http://`, `https://`, or `data:`), with a **Mandatory PAC** toggle and configurable **Bypass list**.
  - **Proxy authentication:** Optional username and password support for **HTTP/HTTPS** (automatic `407` proxy auth) and **SOCKS5 (RFC 1929)** username/password authentication, stored locally in profile preferences and omitted from NetLog/extensions.
  - **Extension coexistence:** Remembers your custom configuration across mode switches; when a `chrome.proxy` extension takes control, the Proxy menu automatically greys out with a *"Managed by an extension"* notice and restores your saved settings once the extension releases control.
- **Ultimatum `#Net` & Low-Level Extension APIs:**
  - **`#Net`** (`hash://` / signed / related URL schemes, `HashNetRequestManager`, Blink `HashNet` API, `settings.hashnet.*` prefs).
  - **`chrome.profiles`**, **`chrome.diskCache`**, **`chrome.hstsCache`**, **`chrome.sqliteCache`**, and **`chrome.localStorages`** extension APIs (enabled under `enable_extensions_core` on Android).
- **UI/UX Options:**
  - **Pure-black AMOLED theme** (`Settings > Appearance > Theme`)
  - **Global Tab Groups ON/OFF toggle** (`Settings > Tabs and tab groups`, **OFF by default**, takes effect immediately without restarting)
  - **Close all open tabs on exit** (`Settings > Privacy and security`)
  - **External download manager** (`Settings > Downloads`, automatically bypassing `.crx` extension downloads)
  - **Disable pull-to-refresh toggle** (`Settings > Gesture settings`)
  - **Skip first-run splash screen**
  - **A secret Bernkastel & Lambdadelta theme (easter egg)**
- **Cleaner UI & Privacy Defaults:**
  - **Disabled Ask Gemini (Glic), Google Discover, Safety Check, and New Tab Page tip cards**
  - **All Autofill & password-saving toggles OFF by default** (still user-toggleable; third-party Android autofill providers and WebAuthn passkeys remain supported)
  - **Preload pages** defaulted to *No preloading*, **Safe Browsing** defaulted to *Off*, and **Access payment methods** defaulted to *Off*

## Building

Set up Chromium `depot_tools` and sync dependencies with `target_os = ["android"]`, then configure `out/Release/args.gn`:

```gn
target_os = "android"
target_cpu = "arm64"
is_desktop_android = true
enable_desktop_android_extensions = true

is_debug = false
is_official_build = true
chrome_pgo_phase = 0
dcheck_always_on = false
is_component_build = false
symbol_level = 0
blink_symbol_level = 0
v8_symbol_level = 0

ffmpeg_branding = "Chrome"
proprietary_codecs = true

# Optional: bump for subsequent BernChrome releases on the same Chromium version
# (tags follow v<chromium>-r<N>; Android versionCode increments by N - 1 while
# keeping versionName, chrome/VERSION, and User-Agent pure <chromium>).
# bernchrome_revision = 1
```

Generate build files and compile the APK:

```bash
gn gen out/Release
autoninja -C out/Release chrome_public_apk
```

The built APK will be output to `out/Release/apks/ChromePublic.apk` with package name `org.bernchrome.browser`.

## Release Naming

Releases use `v<chromium>-r<N>` tags and `BernChrome-<chromium>-r<N>-<abi>.apk` filenames (e.g., `v160.0.8195.92-r1`, `v160.0.8195.92-r2`). Set `bernchrome_revision = N` (1–26) in `args.gn` when cutting additional releases on the same upstream Chromium version so Android `versionCode` increments monotonically while keeping `versionName`, `chrome/VERSION`, and the User-Agent string strictly numeric (`<chromium>`).

## Credits

- The **[Chromium](https://www.chromium.org/)** project and its developers for the browser engine and open-source foundation.
- **[gonzazoid](https://github.com/gonzazoid)** and his **[Ultimatum](https://github.com/gonzazoid/Ultimatum)** fork, which pioneered Android WebExtensions packaging, phone toolbar integration, and many of the mobile UI/UX patches BernChrome builds upon.
