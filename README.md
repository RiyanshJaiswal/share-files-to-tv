# Wi-Fi TV Drop — Send files to Android TV
Send files to TV from iPhone Safari or Android Chrome over Wi-Fi, without a separate phone app. Wi-Fi TV Drop is an open-source Android TV receiver with QR pairing and local file transfer.

1. Install the Android TV APK on Android TV 10 or newer. Keep the TV app open.
2. Connect the TV and your phone to the same trusted network, then scan the TV QR code.
3. Choose a file and tap **Send to TV**. Completed files appear in **Downloads → WiFiDrop**.

## Download and source
- [0.7 signed Sony TV test APK](WiFi-TV-Drop-0.7-TV-Test.apk). It uses local HTTP; a browser warning is expected and the transfer is not encrypted. Don't use sensitive files with this test build.
- [Latest source and tests](WiFi-TV-Drop-source.zip). Open the extracted project in Android Studio with Android SDK 35. The source includes unreleased file-size and support UI changes, so it is newer than the 0.7 APK. Local TLS experiments do not mean trusted HTTPS is ready on the TV.

## Credits and support
Created by Riyansh Jaiswal. App source: [MIT](LICENSE). ZXing retains its upstream terms and notices; see [third-party notices](THIRD_PARTY_NOTICES.md).
Use [GitHub Issues](https://github.com/RiyanshJaiswal/wifi-tv-drop/issues) for support. Hide the TV pairing QR and personal network details in screenshots.
