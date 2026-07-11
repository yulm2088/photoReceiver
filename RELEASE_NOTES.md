# Release Notes - photoReceiver v1.0.0

The initial release of `photoReceiver`, an Android application that transforms your Android TV (STB) into a dedicated LocalSend receiver.

## Key Features
- **Full LocalSend Protocol Support**: Compatible with the latest v2 protocol and the legacy v1 protocol used by various devices.
- **Zero-Click Receiving (Auto-Save)**: Automatically accepts and saves incoming photos from smartphones without requiring manual intervention on the TV.
- **Automatic USB Storage Routing**:
    - **USB drive connected**: Saves to `/photoReceiver/` on the USB stick.
    - **No USB drive detected**: Falls back to `/Pictures/photoReceiver/` on internal storage.
- **Enhanced Multicast Discovery**: Utilizes UDP multicast and mDNS (via JmDNS) to ensure your smartphone finds the STB quickly on the local network.
- **Reliable Background Operation**: Runs as a foreground service to keep waiting for photos even while you are using other apps on your TV.

## Installation and Setup
1. Install the `app-debug.apk` or `app-release.apk` on your Android TV / STB.
2. Launch the app and grant the necessary storage permissions (All Files Access).
3. **IMPORTANT (Sender Settings)**: In the LocalSend app on your smartphone, ensure **"Encryption (HTTPS)" is turned OFF** in the settings.
4. Select photos on your phone and choose `photoReceiver` as the destination.

## Important Notes
- **Receiver Only**: This app is designed solely for receiving files. It does not support sending files from the STB to other devices.
- **Local Network**: Both the sender (phone) and receiver (STB) must be connected to the same local network (Wi-Fi or Ethernet).
- **Android 11+ Devices**: You must enable "All Files Access" for this app in the system settings to allow writing to external USB storage.

---
## Technical Stack
- Kotlin / Jetpack Compose (TV Material 3)
- Ktor Server (CIO)
- JmDNS (mDNS Discovery)
- Coroutines
