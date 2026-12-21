# Share Files to TV · Wi-Fi TV Drop

**Install one app on the TV. No app to install on your phone.** Share photos, videos, documents and APK files from iPhone Safari or Android Chrome over the same home Wi-Fi.

[Download the v0.1 APK](https://github.com/RiyanshJaiswal/share-files-to-tv/releases/download/v0.1/Share-Files-to-TV-0.1-Icon-TV-Test.apk) · [Latest release](https://github.com/RiyanshJaiswal/share-files-to-tv/releases/latest) · [Support and issues](https://github.com/RiyanshJaiswal/share-files-to-tv/issues)

## Send a file

1. Download the **APK** and install it on an Android TV or Google TV running Android TV 10 or later. Open the app and keep it on screen.
2. Put the phone and TV on the same trusted Wi-Fi.
3. **iPhone:** scan with Camera and open Safari. **Android:** scan with Camera or Lens and open Chrome. Neither phone needs an app or APK.
4. Pick a file in your browser and tap **Send to TV**. The TV shows the filename, progress, current MB/s and time left. Find complete files in **Downloads → WiFiDrop**.

## Screenshots and transfer tests

[Open the TV layout preview](transfer-preview.png) · [Open the local test results](transfer-test-results.png)

| Test | Result |
| --- | --- |
| Sony BRAVIA, MKV | Saved at **15.5 MB/s** average |
| Sony BRAVIA, separate 250 MB transfer | **11.4 MB/s** average |
| 0.1 local integrity test | **300 MB** in **1.172 s**, SHA-256 match |

The local test ran on one computer, not over TV Wi-Fi. Real speeds vary with the phone, TV, router and storage. The layout preview uses example data and a demo QR.

## Source and support

[Browse the Android app source](app/) · [Browse the tests](tests/). Clone or fork this repository and open it in Android Studio with Android SDK 35. For installation, use the direct APK linked above. The app source uses the [MIT license](LICENSE); ZXing retains its original [license](ZXing-LICENSE.txt) and [notice](ZXing-NOTICE.txt).

**Test build notice:** This version uses local HTTP. A browser security warning is expected. Use trusted home Wi-Fi and non-sensitive test files. Do not share a live pairing QR.

Created by **Riyansh Jaiswal**. For bugs or suggestions, open a [GitHub issue](https://github.com/RiyanshJaiswal/share-files-to-tv/issues).

