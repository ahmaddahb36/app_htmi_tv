# HA Auto CCTV

Android TV CCTV dashboard for Android 9+.

## Current features
- Landscape, immersive monitoring dashboard designed for TV screens and D-pad navigation.
- Five RTSP camera slots (one large main view and four secondary views).
- Encrypted local storage for camera names, RTSP URLs and facility name using AndroidX Security Crypto.
- VLC-based RTSP playback with TCP transport and a lightweight reconnect watchdog.
- Keeps the display awake while the dashboard is open.
- Works with LAN cameras without requiring internet access.

## Build
GitHub Actions builds a debug APK on every push to `main`.

Download it from **Actions → latest successful run → Artifacts → HA-Auto-CCTV-debug**.

## Configure
Open **الإعدادات**, select a camera, and enter its name and complete RTSP URL, for example:
`rtsp://username:password@192.168.1.20:554/stream1`.

Credentials are stored locally in encrypted preferences. Do not commit camera URLs or passwords to this repository.

## Compatibility
Configured with minSdk 23 and targetSdk 28. The target device (CMORE Android 9) still needs on-device validation for its vendor firmware, hardware decoding, and RTSP camera URL format.

## Limitations
- Prayer-time calculations, radio playback, logo upload, boot auto-start and OLED pixel-shift are not included in this first clean CCTV baseline.
- Android TV firmware may restrict kiosk mode and launch-at-boot behavior.
- Reconnect watchdog retries streams that report themselves as not playing; it cannot guarantee recovery from every camera or network failure.
