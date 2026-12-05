# ImageConv

**ImageConv** — *Image Format Converter*  
*Convert Images. Effortlessly.*

**ImageConv** is a lightweight, offline native Android image format converter built with Kotlin, Jetpack Compose, and Material 3. It decodes and re-encodes images directly on your device—preserving original dimensions, managing transparency accurately, and letting you open, share, or transfer converted photos directly to your Gallery on demand.

## Table of Contents

- [Supported Image Formats](#supported-image-formats)
- [Key Features](#key-features)
- [Technical Architecture](#technical-architecture)
- [Requirements](#requirements)
- [Download & Install APK (GitHub Actions)](#download--install-apk-github-actions)
- [Building with GitHub Actions](#building-with-github-actions)
- [Building Locally with Gradle](#building-locally-with-gradle)
- [Project Structure](#project-structure)
- [Permissions & Privacy](#permissions--privacy)
- [Troubleshooting](#troubleshooting)
- [Developer](#developer)
- [License](#license)

## Supported Image Formats

ImageConv performs real pixel decoding and format re-encoding rather than renaming file extensions.

| Format | Input Support | Output Support | Transparency | Quality Slider (0–100) | Notes |
| --- | :---: | :---: | :---: | :---: | --- |
| **JPG** | Yes | Yes | White background fill | Yes | Lossy JPEG compression |
| **JPEG** | Yes | Yes | White background fill | Yes | Lossy JPEG compression (`.jpeg` extension) |
| **PNG** | Yes | Yes | Preserved (alpha) | Lossless | Lossless compression with full alpha channel |
| **WEBP** | Yes | Yes | Preserved (alpha) | Yes | Uses lossless WebP at 100% on Android 11+ |
| **BMP** | Yes | Yes | Preserved (32-bit BGRA) | Lossless | 24-bit BGR for opaque, 32-bit BGRA for transparent images |
| **GIF / HEIF / AVIF** | Yes | — | Preserved when decoding | — | Can be opened as source images and converted to any output format above |

## Key Features

- **Gallery & File Manager Selection**: Choose photos via the Android Photo Picker or browse any folder using the system Storage Access Framework file picker. Also supports receiving images via Android's system **Share** sheet.
- **Automatic Format Detection**: Inspects binary file header signatures (magic bytes) to detect the true original format, even if a filename has a missing or misleading extension.
- **Live Transparency Preview**: Displays transparent images over a studio checkerboard canvas, and previews the white matte backdrop automatically when converting a transparent image to `JPG` or `JPEG`.
- **EXIF Orientation Handling**: Automatically applies EXIF rotation and flip metadata so portrait camera photos are encoded upright.
- **Original Dimensions Preserved**: Maintains source pixel width and height by default, with memory-safe guards to prevent out-of-memory crashes on very large files.
- **Quality Control**: Fine-tune output quality from `0` to `100` with quick presets (`60%`, `80%`, `90%`, `100%`) for lossy formats (`JPG`, `JPEG`, `WEBP`).
- **Custom Output Filenames**: Edit the destination filename with automatic sanitization and extension protection.
- **No Forced App Storage**: Conversions run in temporary cache so no unnecessary folders are created; transfer converted photos to your device **Gallery** with one tap whenever you choose.
- **Instant Open & Share**: View converted images in any installed gallery/viewer app or share them immediately after conversion.
- **Native Android Navigation**: Built with Jetpack Navigation Compose with adaptive bottom navigation (phones) and navigation rail (tablets/landscape), plus full back-button support between Converter and Settings.
- **Material 3 Light & Dark Themes**: Supports System, Light, and Dark appearance modes with an adaptive layout for phones, foldables, and tablets.
- **Settings & About**: Dedicated Settings screen for theme appearance and an About & Developer section.
- **Clean & Self-Contained**: Works completely offline with no accounts, analytics, advertisements, or external servers.

## Technical Architecture

- **Language**: Kotlin
- **UI**: Jetpack Compose with Material Design 3
- **Architecture**: MVVM (`ViewModel` + `StateFlow`) with separation between UI, storage repository, and image conversion engine
- **Image Engine**:
  - `ImageFormatDetector` for binary header signature inspection
  - `ImageConverter` using Android `BitmapFactory`, `ImageDecoder` (API 28+ fallback), `ExifInterface`, and `Bitmap.compress`
  - `BmpCodec` pure-Kotlin encoder producing spec-compliant 24-bit BGR (`BITMAPINFOHEADER`) and 32-bit BGRA (`BITMAPV4HEADER`) Windows Bitmap files
- **Navigation**: Jetpack Navigation Compose (`NavHost` + adaptive `NavigationBar` / `NavigationRail`)
- **Gallery Export**: On-demand transfer via `MediaStore` on Android 10+ (API 29+) and `Environment.DIRECTORY_PICTURES` with `MediaScannerConnection` + `FileProvider` on Android 8.0–9 (API 26–28)
- **Build System**: Gradle Kotlin DSL with Version Catalog (`gradle/libs.versions.toml`)

## Requirements

- **Minimum Android Version**: Android 8.0 Oreo (API level 26)
- **Target & Compile SDK**: Android API 36
- **Build Tools (for local builds)**:
  - JDK 21 (Temurin or compatible distribution)
  - Android SDK with Build Tools and Platform matching `app/build.gradle.kts`

## Download & Install APK (GitHub Actions)

You can download a ready-to-install debug APK directly from this repository's GitHub Actions builds:

1. Open the repository on GitHub and go to the **Actions** tab.
2. Select the latest completed **Build Android Debug APK** workflow run.
3. Scroll down to the **Artifacts** section and click **ImageConv-debug-apk** to download the ZIP archive.
4. Extract the ZIP archive to obtain `app-debug.apk`.
5. Transfer `app-debug.apk` to your Android device (Android 8.0 or newer).
6. Tap the APK file on your device to install it. If prompted, allow installing unknown apps from your browser or file manager in Android settings.

## Building with GitHub Actions

This repository includes a pre-configured workflow at `.github/workflows/android.yml` that runs on `ubuntu-latest`:

- **Automatic Builds**: Triggered on every push to the `main` branch.
- **Manual Builds**: Go to **Actions** → **Build Android Debug APK** → click **Run workflow**.

The workflow automatically sets up JDK 21, configures the Android SDK, caches Gradle dependencies, ensures a debug signing keystore is present, runs `./gradlew assembleDebug`, and publishes `app/build/outputs/apk/debug/app-debug.apk` as a downloadable artifact. No repository secrets or API keys are required.

## Building Locally with Gradle

1. Clone the repository:

   ```bash
   git clone <your-repository-url>
   cd <repository-folder>
   ```

2. Ensure you have JDK 21 installed and `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) pointing to your Android SDK directory.

3. Ensure a debug keystore exists in the project root (only needed once if `debug.keystore` is not already present):

   ```bash
   keytool -genkeypair -v \
     -keystore debug.keystore \
     -storepass android \
     -alias androiddebugkey \
     -keypass android \
     -keyalg RSA \
     -keysize 2048 \
     -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```

4. Build the debug APK:

   - **macOS / Linux**:
     ```bash
     chmod +x ./gradlew
     ./gradlew assembleDebug
     ```
   - **Windows (Command Prompt / PowerShell)**:
     ```bat
     gradlew.bat assembleDebug
     ```

5. The compiled APK will be generated at:

   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```

6. To run local JVM unit tests:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

## Project Structure

```text
.
├── .github/
│   └── workflows/
│       └── android.yml
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── converter/
│       │   │   │   ├── BmpCodec.kt
│       │   │   │   ├── ImageConverter.kt
│       │   │   │   └── ImageFormatDetector.kt
│       │   │   ├── data/
│       │   │   │   ├── ImageFormat.kt
│       │   │   │   ├── ImageModels.kt
│       │   │   │   └── ImageStorageRepository.kt
│       │   │   ├── ui/
│       │   │   │   ├── PixelConvertScreen.kt
│       │   │   │   ├── SettingsScreen.kt
│       │   │   │   ├── components/
│       │   │   │   │   ├── ConversionControls.kt
│       │   │   │   │   ├── ResultAndEmptyCards.kt
│       │   │   │   │   └── StudioPreviewCard.kt
│       │   │   │   └── theme/
│       │   │   │       ├── Color.kt
│       │   │   │       ├── Theme.kt
│       │   │   │       └── Type.kt
│       │   │   └── viewmodel/
│       │   │       └── PixelConvertViewModel.kt
│       │   └── res/
│       │       ├── drawable/
│       │       ├── font/
│       │       ├── mipmap-*/
│       │       ├── values/
│       │       └── xml/
│       └── test/
│           └── java/com/example/
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
├── .gitignore
└── README.md
```

## Permissions & Privacy

ImageConv is designed to operate completely offline with minimal permissions:

- **100% On-Device Processing**: All image decoding, format conversion, and encoding happen locally on your Android device. ImageConv does not request `INTERNET` permission and never uploads or transmits your images anywhere.
- **No Broad Media Read Permissions**: Image selection relies exclusively on the zero-permission Android Photo Picker (`PickVisualMedia`) and system file picker (`OpenDocument`). The app only accesses the specific file you explicitly choose.
- **Gallery Transfer**:
  - **Android 10+ (API 29+)**: Uses `MediaStore` to transfer photos to your Gallery when you tap **Save to Gallery**, with **no runtime storage permissions required**.
  - **Android 8.0–9 (API 26–28)**: Requests `WRITE_EXTERNAL_STORAGE` (scoped strictly via `android:maxSdkVersion="28"`) only when you explicitly choose to transfer a photo to your Gallery.

## Troubleshooting

- **Permission denied when running `./gradlew` on Linux/macOS**:
  Run `chmod +x ./gradlew` before executing Gradle commands.
- **Missing `debug.keystore` error during local build**:
  `debug.keystore` is excluded in `.gitignore`. Generate a standard debug keystore in the project root using the `keytool` command shown in [Building Locally with Gradle](#building-locally-with-gradle). The GitHub Actions workflow generates this automatically.
- **Java version mismatch**:
  Ensure `JAVA_HOME` points to JDK 21 (or JDK 17+). Verify with `java -version`.
- **Android SDK license not accepted**:
  Run `sdkmanager --licenses` locally to accept required Android SDK licenses.
- **Stale Gradle cache issues**:
  Re-run with `./gradlew assembleDebug --rerun-tasks` or clear the local `.gradle` cache directory.

## Developer

Developed by **Ayush Ranjan**

- **Telegram**: [@ayush9942](https://t.me/ayush9942)
- **GitHub**: [@ayush9942](https://github.com/ayush9942)

## License

This project currently has no specified open-source license. All rights remain with the repository owner until a license is explicitly added.
