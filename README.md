# Lumina Studio (Android / Kotlin / Matter over Wi-Fi)

Lumina Studio is a privacy-first native Android application written in **Kotlin** and **Jetpack Compose** for controlling Matter-certified Wi-Fi smart light bulbs directly over your local network.

## Privacy Architecture

- **Zero Google Dependencies**: Does not include Google Play Services (`play-services-home`), Google ML Kit, Firebase, or Google Auto Backup (`android:allowBackup="false"`).
- **Zero Vendor Cloud Calls**: Communicates exclusively with smart bulbs over local BLE (during initial commissioning) and local Wi-Fi IPv6/mDNS (`_matter._tcp.`).
- **On-Device Storage**: Paired bulb metadata, custom color presets, and schedules reside strictly in a local Room database and Android Keystore-backed encrypted preferences.

## Matter Transport Modes

1. **Out-of-the-Box (`app/libs/` empty)**:
   - Uses `src/standalone/java` and compiles/runs immediately as standard `debug` / `release` in Android Studio.
   - Includes the real local QR payload parser (`MT:...`), CameraX + ZXing offline QR scanner, Android `BluetoothLeScanner` Matter discriminator filter, `NsdManager` local `_matter._tcp.` discovery, Room persistence, and `AlarmManager`/`WorkManager` scheduler, backed by a local loopback node responder for testing without physical bulbs.
2. **Physical Matter Bulb Control (`app/libs/` populated)**:
   - Uses `src/matterNative/java` with the standalone open-source `connectedhomeip` Android SDK (`ChipDeviceController`, `AndroidChipPlatform`, `AndroidBleManager`, `ChipClusters`) — zero Google Play Services and zero vendor cloud servers.
   - Because `connectedhomeip` is not published on Maven Central, build the Android binaries on Linux, macOS, or **Windows WSL2 (Ubuntu)** with Android SDK + NDK (`ANDROID_HOME` and `ANDROID_NDK_HOME` set):
     ```bash
     git clone https://github.com/project-chip/connectedhomeip.git
     cd connectedhomeip
     git submodule update --init
     source scripts/bootstrap.sh
     ./scripts/build/build_examples.py --target android-arm64-chip-tool build
     ```
   - Copy the generated JARs from `out/android-arm64-chip-tool/lib/...` into `app/libs/`:
     - `CHIPController.jar`
     - `CHIPClusters.jar`
     - `CHIPInteractionModel.jar`
     - `OnboardingPayload.jar`
     - `AndroidPlatform.jar`
   - Copy the native libraries into `app/src/main/jniLibs/arm64-v8a/`:
     - `libCHIPController.so`
     - `libc++_shared.so`
   - Click **Sync Project with Gradle Files** in Android Studio — `app/build.gradle.kts` automatically switches to `src/matterNative/java` when `app/libs/` contains `.jar` or `.aar` files.
