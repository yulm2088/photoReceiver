# photoReceiver

`photoReceiver` is an Android application designed for Android TV (STB) that acts as a **LocalSend** receiver. It allows you to send photos from your smartphone (using the LocalSend app) and automatically saves them to a connected USB memory stick or internal storage.

## Features

*   **LocalSend Protocol Support**: Compatible with both v1 and v2 protocols.
*   **Automatic Discovery**: Support for UDP multicast and mDNS (Multicast DNS) so your phone can easily find the STB.
*   **Auto-Save**: Automatically saves incoming photos to:
    1.  Connected USB Drive (under `LocalSendReceived/`)
    2.  Internal Storage (`Pictures/LocalSendReceived/`) if no USB drive is detected.
*   **Receive Only**: Designed as a dedicated receiver; no transmission features for simplicity and security.
*   **Background Service**: Runs as a foreground service to ensure it stays active even when the app is in the background.

## Screenshots

*(You can add screenshots here after uploading to GitHub)*

## Getting Started

### Prerequisites

*   Android TV or STB running Android 8.0 (API 26) or higher.
*   Smartphone with the [LocalSend](https://localsend.org/) app installed.
*   Both devices must be on the same local network (Wi-Fi or Ethernet).

### Download APK 

https://github.com/yulm2088/photoReceiver/releases

### Installation

1.  Build the APK using Android Studio or Gradle:
    ```bash
    ./gradlew assembleDebug
    ```
2.  Install the generated APK on your Android TV/STB.
3.  Launch the app and grant the necessary storage permissions (All Files Access is required for USB writing on Android 11+).

### Usage

1.  Open `photoReceiver` on your TV. It will display the device's IP address.
2.  Open **LocalSend** on your smartphone.
3.  **Important**: In LocalSend settings on your phone, ensure **Encryption (HTTPS)** is turned **OFF** (this app currently uses HTTP for local transfer).
4.  Select photos on your phone and choose "photoReceiver-STB" as the destination.
5.  Photos will be saved automatically without requiring manual acceptance on the TV.

## Development

### Built With

*   **Kotlin** - Primary language.
*   **Jetpack Compose** - UI framework (TV Material 3).
*   **Ktor** - Lightweight web server for handling the LocalSend API.
*   **JmDNS** - mDNS implementation for device discovery.
*   **Coroutines** - For asynchronous network and file I/O operations.

### Project Structure

*   `app/src/main/java/.../LocalSendService.kt`: Core logic for the web server and file saving.
*   `app/src/main/java/.../LocalSendModels.kt`: Data models for the LocalSend protocol.
*   `app/src/main/java/.../MainActivity.kt`: User interface and permission handling.

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## Disclaimer

This is a third-party implementation of the LocalSend protocol and is not affiliated with the official LocalSend project.
