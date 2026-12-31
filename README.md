# BernChrome

BernChrome is a Chromium-based Android browser (currently based on Chromium **159.0.8154.112**) focused on full **WebExtensions support (including Manifest V2)** and practical mobile UI/UX enhancements.

## Features

- **Android WebExtensions (Manifest V2 & V3):**
  - Built on Chromium's native Android extensions engine (`is_desktop_android = true`) with full phone toolbar support (`ToolbarPhone`) and the Extensions app menu.
  - **Manifest V2 support restored:** MV2 extensions (including `webRequestBlocking`, background pages/scripts, `browser_action`/`page_action`, e.g. uBlock Origin) can be installed, enabled, and used without deprecation blocking.
  - **Off-store `.crx` & `.zip` sideloading:** Direct off-store `.crx` downloads trigger the native install confirmation dialog, and Developer Mode on `chrome://extensions` includes a **Load .crx / .zip** picker alongside **Load unpacked**.
- **UI/UX Options:**
  - **Close all open tabs on exit** (`Settings > Privacy and security`)
  - **External download manager** (`Settings > Downloads`, automatically bypassing `.crx` extension downloads)
  - **Disable pull-to-refresh toggle** (`Settings > Gesture settings`)
  - **Skip first-run splash screen**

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

Releases use `v<chromium>-r<N>` tags and `BernChrome-<chromium>-r<N>-<abi>.apk` filenames (e.g., `v159.0.8154.112-r1`, `v159.0.8154.112-r2`). Set `bernchrome_revision = N` (1–26) in `args.gn` when cutting additional releases on the same upstream Chromium version so Android `versionCode` increments monotonically while keeping `versionName`, `chrome/VERSION`, and the User-Agent string strictly numeric (`<chromium>`).
