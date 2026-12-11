# TXT to PDF batch converter

**English** · [Français](README.fr.md) · [Deutsch](README.de.md) · [Русский](README.ru.md) · [中文](README.zh.md) · [हिन्दी](README.hi.md)

**TXT → PDF** is an Android app that converts plain text files (`.txt`) to PDF – one file, several files or a whole folder at once. Everything happens on the device: the app has no internet permission and uses no external libraries.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

<p>
<img src="docs/screenshots/en/1-language-selection.png" width="200" alt="Language selection on first start">
<img src="docs/screenshots/en/2-progress.png" width="200" alt="Conversion in progress">
<img src="docs/screenshots/en/3-result.png" width="200" alt="Result">
<img src="docs/screenshots/en/4-settings.png" width="200" alt="Settings">
</p>

## Features

- **Batch conversion:** pick one or several `.txt` files, or a whole folder – every `.txt` file in it is converted.
- **Output folder of your choice.** In folder mode the PDFs can also be saved next to the source files.
- **Clean A4 layout:** monospace font, automatic line and page breaks, UTF-8 (a byte order mark is removed), tabs become four spaces, overlong words are split.
- **Progress** in percent with elapsed time and estimated remaining time – in the app and in the notification.
- **Background work:** the conversion keeps running when you leave the app (foreground service with a cancel button, within Android's limit of 6 hours per day for this kind of service).
- **11 languages:** English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic (right to left), Bengali, Portuguese, Russian and Urdu. On the first start the app opens in English and asks for your language; you can change it later in the settings.
- **Reset** button for all inputs and an **Exit** button.
- **Debug log** as a `.txt` file that you can view, share, save or delete in the app (details below).

## How to use

1. Choose **Single files** or **Whole folder**.
2. Tap **Select text files** or **Select folder**.
3. Tap **Choose output folder** (in folder mode you can skip this; the PDFs then go into the source folder).
4. Tap **Convert to PDF**. Each `example.txt` becomes `example.pdf`. An existing PDF with the same name is replaced.

## Privacy

- No internet permission, no analytics, no ads, no accounts.
- Files are opened through Android's file picker (Storage Access Framework); the app does not ask for access to all your storage.
- The debug log stays in the app's private storage. It only leaves the device if you share or save it yourself.

## Debug log

The log helps to find errors. It is written automatically during the first 24 hours after installation, and afterwards only during the first minute after each app start. In **Settings → Debug log** you can

- set the number of minutes after each start, or log permanently,
- switch logging on instantly (until the app is closed),
- open the logs and share, save or delete them.

## Permissions

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep converting while the app is in the background |
| `POST_NOTIFICATIONS` | Show progress and the cancel button in the notification (optional) |
| `WAKE_LOCK` | Keep the processor awake during a conversion |

## Verify the download

The file `SHA256SUMS.txt` on the Releases page contains the SHA-256 checksum of the APK. The APK is signed with this certificate (SHA-256 fingerprint):

```
7E:FE:CB:01:BB:B2:BC:27:68:59:31:BE:C6:EA:A0:91:E6:DF:EF:32:6C:14:F3:DF:1E:AE:B5:AA:81:4D:15:DA
```

## Build from source

1. Open the folder in Android Studio (**File → Open**). Gradle syncs automatically (wrapper 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17).
2. Select the build variant `githubDebug` and press **Run ▶**, or in a terminal:
   ```
   ./gradlew assembleGithubDebug
   ```
3. For a signed release build, create a file `github-signing.properties` in the project folder (it is ignored by Git) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleGithubRelease`.

Technical details: Kotlin, Jetpack Compose, `android.graphics.pdf.PdfDocument`; `minSdk 26`, `targetSdk 35`.

## License

Apache License 2.0 – see [LICENSE](LICENSE).

---

*The translations of this page were made with the help of AI.*
