# Futuristic Sound v2.0 — Redmi Note 13 5G (HyperOS 3.0.3.0 / Android 15)

Complete Kotlin + Jetpack Compose Android 15 Studio App — **Ready for GitHub Actions APK Build**.

## What Was Fixed in v2.0
1. **Complete 5-Tab UI**: Home Dashboard, 25-Event Sound Mixer (Volume + Pitch + Trigger Badges + Preset Picker + Custom MP3 Upload), Live Event Catcher + Custom Rules, Built-in Live Test Lab (Dialer + Keyboard + Gesture Simulator), and HyperOS 3.0.3.0 Setup Guide.
2. **All 24 Built-in Sci-Fi Sounds Play 100% Reliably**: Synthesized at 22050 Hz (~350 KB total) so Android 15's 1 MB SoundPool cap is NEVER exceeded + automatic `MediaPlayer` fallback + **Media Audio Channel** default (fixes silent sounds on HyperOS).
3. **Permanent Custom Audio Picker**: Picked MP3/WAV/OGG files are copied into internal app storage so Android 15 never revokes file permissions after reboot.
4. **Live Event Catcher Popup + In-App Log (No Developer Mode Needed!)**: Uses `TYPE_ACCESSIBILITY_OVERLAY` with `TYPE_APPLICATION_OVERLAY` fallback, plus records live events directly inside the **Catcher** tab with 1-tap binding to Swipe Back, Control Center, Notification Panel, Recents, or Custom Rules!
5. **Upgraded HyperOS 3.0 Gesture Detection**: Scans live interactive `windows` (`Control Center`, `Notification Shade`, `Edge Back Arrow`), back-stack pops, edge helper strips, keyboard, dialer, Gmail, SMS, WhatsApp, and calls.

## Build APK on GitHub Actions
1. Upload ALL files from this ZIP to your GitHub repo (overwrite old files!).
2. Go to **Actions** → **Build Futuristic Sound v2 APK** → **Run workflow**.
3. Download **`FuturisticSound-v2-HyperOS-Android15-APK`** from Artifacts and install `app-debug.apk`.
