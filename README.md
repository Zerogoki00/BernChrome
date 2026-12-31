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
dcheck_always_on = false
is_component_build = false
symbol_level = 0
blink_symbol_level = 0
v8_symbol_level = 0

ffmpeg_branding = "Chrome"
proprietary_codecs = true
```

Generate build files and compile the APK:

```bash
gn gen out/Release
autoninja -C out/Release chrome_public_apk
```

The built APK will be output to `out/Release/apks/ChromePublic.apk` with package name `org.bernchrome.browser`.
