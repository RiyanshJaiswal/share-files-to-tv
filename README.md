# Wi-Fi TV Drop — Send files to Android TV

**Install one app on your TV. No app to install on your phone.** Send photos, videos, documents or APK files from iPhone Safari or Android Chrome over your home Wi-Fi. Scan the TV's QR code, choose a file in your browser, and watch it arrive.

[Download the 0.1 Android TV test APK](https://github.com/RiyanshJaiswal/wifi-tv-drop/raw/refs/heads/main/WiFi-TV-Drop-0.1-TV-Test.apk) · [Download the source and tests](WiFi-TV-Drop-0.1-source.zip) · [Get support](https://github.com/RiyanshJaiswal/wifi-tv-drop/issues)

## How to send a file

1. Download and install the APK **on your Android TV or Google TV** (Android TV 10+). Open Wi-Fi TV Drop and leave it on screen.
2. Put the TV and phone on the **same trusted Wi-Fi**.
3. **iPhone:** Scan the QR with Camera and open Safari. **Android:** Scan with Camera or Lens and open Chrome.
4. Pick a photo or video using **Photos & Videos**, or use **Browse Files**. Tap **Send to TV**. The same QR works for more files while that session is open; scan again after restarting the TV app or refreshing its QR.
5. On the TV, watch the filename, progress, live speed and estimated time left. When it says **Saved**, find the file in **Downloads → WiFiDrop**. The in-app list clears after reopening, but completed downloads stay on the TV.

## What it looks like

![TV layout preview with transfer progress and a demo QR](transfer-preview.png)

*Layout preview with sample data, not a screenshot captured on the TV. The demo QR is not for pairing.*

## Measured transfer speed

- **Physical Sony BRAVIA test (build 0.7):** an MKV transfer saved at **15.5 MB/s average**. A separate **250 MB** transfer averaged **11.4 MB/s**. Speeds depend on the phone, router, TV, and storage.
- **Local check (0.1):** a **300 MB** test file transferred in **1.172 seconds**, with a matching SHA-256. This ran on one host and is **not TV Wi-Fi performance**.
<details>
<summary>View the original local test output (build 0.5)</summary>

![Test output: 300 MB transferred in 2.159 seconds at 138.9 MB/s on one host](transfer-test-results.png)

This earlier run is separate from the 0.1 result above. Neither local run measures Sony TV Wi-Fi performance.

</details>

- MB/s means **megabytes per second**, not megabits. The TV measures receive speed independently from the browser.

> **Test build:** The sender still uses local HTTP, not trusted HTTPS. The browser may show “Connection is not secure.” Use a trusted network, send only non-sensitive files while testing, and keep the pairing QR private. This APK is not a Google Play release.

## Source, license and support

Open the source archive in Android Studio with Android SDK 35. Receiver and browser tests are included. This first public version is **0.1**; the earlier 0.7 build was a test. The 0.1 APK has the same signing certificate and a higher Android version code than the 0.7 APK, for in-place updates.

Created by **Riyansh Jaiswal**. App source: [MIT](LICENSE). ZXing retains its original [license](ZXing-LICENSE.txt) and [notice](ZXing-NOTICE.txt). For bugs or feedback, use [GitHub Issues](https://github.com/RiyanshJaiswal/wifi-tv-drop/issues) and omit pairing QR codes and network details.
