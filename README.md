# ImageConv

**ImageConv v2.2** — *Offline Image & PDF Utility Toolkit*  
*Convert Images. Effortlessly.*

**ImageConv** is a fast, 100% offline native Android toolkit built with Kotlin, Jetpack Compose, Material Design 3, and a sleek Liquid Glass interface. Starting from its signature Image Format Converter, ImageConv v2.2 delivers a complete **25-tool suite** spanning Image Tools, full PDF editing and organization, a multi-page Document Scanner, on-device OCR, and everyday developer/media utilities—all running locally on your device with zero cloud uploads or forced app storage folders.

## Table of Contents

- [What's New in v2.2](#whats-new-in-v22)
- [Main Navigation](#main-navigation)
- [Toolkit Features (25 Offline Tools)](#toolkit-features-25-offline-tools)
- [Supported Image Formats](#supported-image-formats)
- [Technical Architecture](#technical-architecture)
- [Requirements](#requirements)
- [Download & Install APK (GitHub Actions & Releases)](#download--install-apk-github-actions--releases)
- [Building with GitHub Actions](#building-with-github-actions)
- [Building Locally with Gradle](#building-locally-with-gradle)
- [Project Structure](#project-structure)
- [Permissions & Privacy](#permissions--privacy)
- [Troubleshooting](#troubleshooting)
- [Developer](#developer)
- [License](#license)

## What's New in v2.2

- **Grouped Feature Hubs (`Images` • `PDF` • `Utilities`)**: Reorganized navigation into three swipeable hubs with grouped category cards and instant cross-app tool search.
- **Full-Screen PDF Watermark Gesture Studio**: Open any PDF in an edge-to-edge gesture canvas with direct 1-finger drag positioning and 2-finger pinch-to-resize / twist-to-rotate controls, **16 bundled fonts**, custom PNG/SVG logo watermarks, full hex color picker, opacity tuning, tiling layouts, and single/range/all-page scopes.
- **PDF Clickable Hyperlinks & In-PDF Font Detection**: Tap or resize link boxes anywhere on a PDF page, normalize `https://`, `mailto:`, and `tel:` targets, auto-detect fonts already embedded in the PDF, and apply matching typography cleanly.
- **Developer Logs & Crash Diagnostics**: Built-in local log viewer and crash reporter in Settings with search, severity filters, clipboard copy, and `.txt` export—no ADB needed.
- **In-App GitHub Releases Update Checker**: Optional release check against `Ayush9942/ImageConv` with direct links to official GitHub Releases and the developer Telegram Releases channel.

## Main Navigation

ImageConv uses a swipeable three-hub layout powered by a floating Liquid Glass navigation bar (`Images`, `PDF`, `Utilities`) plus a top-bar **Settings** screen:

- **Images**: Grouped cards for *Convert & Optimize*, *Edit & Metadata*, *Scan & Extract*, and *Quick PDF & Compare*, alongside instant search across all 25 tools and an inline update banner when a newer release is available.
- **PDF**: Dedicated PDF workspace grouped into *Create & Convert*, *Organize Pages*, *Edit & Optimize*, and *Security & Info*.
- **Utilities**: Quick-access groups for *Text & Developer*, *Color, Compare & Layout*, and *Scan & Inspect*.
- **Settings**: Theme selector (System, Light, Dark), temporary working-cache cleanup, GitHub App Updates checker, **Developer Logs & Crash Reports**, and the **About & Developer** links.

## Toolkit Features (25 Offline Tools)

### Image Tools (5)
- **Image Format Converter**: Real pixel decoding and re-encoding across `JPG`, `JPEG`, `PNG`, `WEBP`, and `BMP` with automatic header format detection, transparency handling (preserved in PNG/WEBP/32-bit BMP; solid white fill for JPG/JPEG), EXIF orientation correction, quality control (`0–100`), and custom filenames.
- **Image Compressor**: Compress single or batch images using a custom quality slider or binary-search target file size in KB.
- **Image Resizer**: Resize single or batch images with custom pixel dimensions, aspect ratio lock, and quick scale presets (`25%`, `50%`, `75%`, `150%`).
- **Image Editor**: Interactive crop overlay, 90° rotate, horizontal/vertical flip, brightness, contrast, saturation controls, and 8 live visual filters.
- **EXIF Viewer & Metadata Editor**: Inspect camera, date, lens, and GPS metadata, edit tags or strip private metadata cleanly, and export a new copy without altering the original file.

### Document Scanner (1)
- **Multi-Page Document Scanner**: Capture with your device camera or import photos, run automatic document edge detection, fine-tune all 4 corners manually, apply homography perspective correction, remove uneven shadows and whiten paper backgrounds, choose `Magic Color`, `B&W`, `Grayscale`, or `Original` filters, reorder/manage multiple pages, and export as a clean multi-page **PDF** or **JPG/PNG** images.

### PDF Tools (13)
- **PDF Editor**: All-in-one interactive PDF studio featuring:
  - **Text**: Tap-to-place custom text overlays and highlight annotations.
  - **Links**: Add clickable URI/email/phone hotspots anywhere on a page, with auto-detected PDF fonts so link labels match the document's existing typeface.
  - **Signatures**: Draw smooth hand-drawn signatures on a touch canvas and place them onto pages.
  - **Watermark Studio**: Launch the full-screen gesture canvas to move, pinch-scale, and twist-rotate text or PNG/SVG logo watermarks with 16 bundled fonts, full hex colors, opacity, tiled grids, and custom page ranges.
- **Image to PDF**: Combine one or multiple images into a single PDF with `Fit Image`, `A4`, or `Letter` page sizing and adjustable margins.
- **PDF to Image**: Render PDF pages into crisp `JPG` or `PNG` images with custom scale/DPI.
- **PDF Compressor**: Re-encode PDF pages at configurable quality and resolution presets to reduce file size.
- **Merge PDF**: Combine multiple PDF documents in custom order into a single file.
- **Split PDF**: Extract custom page ranges (e.g., `1-3, 5, 7-9`) into a new PDF.
- **Add Pages to PDF**: Append pages from another PDF or insert images into an existing PDF.
- **Remove Pages**: Select and remove unwanted pages cleanly.
- **Reorder Pages**: Rearrange PDF page order interactively before saving.
- **Rotate PDF Pages**: Rotate all pages or a specific page range by `90°`, `180°`, or `270°`.
- **PDF Metadata Viewer**: Inspect page count, file size, PDF version, encryption status, title, author, subject, creator, producer, and timestamps.
- **Page Numbering**: Stamp customizable page numbers (`1`, `1 / N`, `Page 1 of N`) in 5 header/footer positions.
- **PDF Password Protection**: Encrypt PDFs with user and owner passwords using standard AES-128 PDF encryption.

### More Utilities (6)
- **OCR Text Extractor**: Extract selectable, editable text from images and multi-page PDFs completely offline via on-device ML Kit Text Recognition, with Copy All and `.txt` export.
- **Base64 Image Converter**: Encode images or uploaded `.txt` files to Base64 (with optional Data URI prefix) and decode pasted Base64 strings or uploaded `.txt` files back into `PNG`, `JPG`, or `WEBP` images.
- **Color Picker**: Tap or drag across any image to sample exact `HEX`, `RGB`, and `HSL` values with one-tap copy plus an auto-extracted 6-color dominant palette.
- **Image Comparison**: Interactive draggable before/after split curtain with side-by-side resolution and file-size delta metrics.
- **Image Contact Sheet**: Arrange up to 30 photos into a customizable grid sheet with column count, spacing, light/dark canvas, and optional filename captions.
- **SVG Viewer**: Open `.svg` files or paste raw SVG XML, inspect intrinsic dimensions and `viewBox`, zoom with Checkerboard/White/Dark backdrops, and export high-resolution `1x–4x` `PNG` or `JPG` images.

## Supported Image Formats

| Format | Input Support | Output Support | Transparency | Quality Slider (0–100) | Notes |
| --- | :---: | :---: | :---: | :---: | --- |
| **JPG** | Yes | Yes | White background fill | Yes | Lossy JPEG compression |
| **JPEG** | Yes | Yes | White background fill | Yes | Lossy JPEG compression (`.jpeg` extension) |
| **PNG** | Yes | Yes | Preserved (alpha) | Lossless | Lossless compression with full alpha channel |
| **WEBP** | Yes | Yes | Preserved (alpha) | Yes | Uses lossless WebP at 100% on Android 11+ |
| **BMP** | Yes | Yes | Preserved (32-bit BGRA) | Lossless | 24-bit BGR for opaque, 32-bit BGRA for transparent images |
| **GIF / HEIF / AVIF / SVG** | Yes | — | Preserved when decoding | — | Supported as source inputs for conversion and rendering |

## Technical Architecture

- **Language**: Kotlin
- **UI**: Jetpack Compose with Material Design 3 + custom Liquid Glass design system (`ui/glass/`)
- **Architecture**: MVVM + modular offline processing engines (`converter/`, `tools/image/`, `tools/pdf/`, `tools/scanner/`, `tools/utilities/`)
- **Core Libraries**:
  - Android `BitmapFactory`, `ImageDecoder`, `Canvas`, `Matrix`, and `PdfRenderer`
  - `androidx.exifinterface` for EXIF metadata inspection and editing
  - `PDFBox-Android` for offline PDF creation, merging, splitting, TrueType font embedding, clickable link annotations, watermarking, page numbering, and AES-128 encryption
  - On-device ML Kit Text Recognition (`com.google.mlkit:text-recognition`) for offline OCR
  - `AndroidSVG` for native vector rendering, SVG watermark stamping, and raster export
  - Jetpack Navigation Compose (`NavHost`, `HorizontalPager`)
- **Export & Saving**: Preview before export, custom filenames, one-tap **Save to Gallery** (`MediaStore` on Android 10+), **Save File** to any user-chosen folder via Storage Access Framework (`CreateDocument`), **Open**, and **Share** (`FileProvider`). Original user files are never overwritten.

## Requirements

- **Minimum Android Version**: Android 8.0 Oreo (API level 26)
- **Target & Compile SDK**: Android API 36
- **Build Tools (for local builds)**:
  - JDK 21 (Temurin or compatible distribution)
  - Android SDK with Build Tools and Platform matching `app/build.gradle.kts`

## Download & Install APK (GitHub Actions & Releases)

1. Download the latest signed release APK from **GitHub Releases** or follow release announcements on the Telegram channel ([t.me/Ayuuu_Release](https://t.me/Ayuuu_Release)).
2. Alternatively, open this repository on GitHub, go to the **Actions** tab, select the latest completed **Build Android APK** workflow run, and download **ImageConv-release-apk** or **ImageConv-debug-apk** under **Artifacts**.
3. Transfer the APK to your Android device (Android 8.0+) and install it.

## Building with GitHub Actions

The included workflow at `.github/workflows/android.yml` builds automatically on every push to `main` (and supports manual triggers via **Actions → Build Android APK → Run workflow**). It installs JDK 21, configures the Android SDK, generates signing keystores if absent, compiles both `./gradlew assembleDebug` and the R8-minified `./gradlew assembleRelease`, and uploads `app-release.apk` and `app-debug.apk` as downloadable artifacts.

## Building Locally with Gradle

1. Clone the repository:

   ```bash
   git clone <your-repository-url>
   cd <repository-folder>
   ```

2. Ensure JDK 21 is installed and `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) points to your Android SDK directory.

3. Generate a debug keystore in the project root if `debug.keystore` does not already exist:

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
   - **Windows**:
     ```bat
     gradlew.bat assembleDebug
     ```

5. Find the APK at `app/build/outputs/apk/debug/app-debug.apk`.

6. Run unit tests locally:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

## Project Structure

```text
.
├── .github/workflows/android.yml
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── ImageConvApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── converter/           # Format detector, BMP codec, image converter
│       │   │   ├── data/                # Format models, Gallery repository, ToolkitExportHelper
│       │   │   ├── logging/             # AppLogger & local crash report storage
│       │   │   ├── tools/
│       │   │   │   ├── image/           # Compressor, Resizer, Editor, EXIF engine
│       │   │   │   ├── pdf/             # 13-feature PDFBox + PdfRenderer + font/link engine
│       │   │   │   ├── scanner/         # Edge detection, perspective warp & shadow removal
│       │   │   │   └── utilities/       # OCR, Base64, Color Picker, Contact Sheet, SVG engine
│       │   │   ├── ui/
│       │   │   │   ├── ToolsHubScreen.kt        # Images hub & global tool search
│       │   │   │   ├── PdfHubScreen.kt          # Grouped PDF workspace
│       │   │   │   ├── UtilitiesHubScreen.kt    # Grouped Utilities workspace
│       │   │   │   ├── PixelConvertScreen.kt
│       │   │   │   ├── SettingsScreen.kt
│       │   │   │   ├── DeveloperLogsScreen.kt
│       │   │   │   ├── components/      # Grouped hub cards, export cards & studio UI
│       │   │   │   ├── glass/           # Liquid Glass backdrop, nav bar, cards & buttons
│       │   │   │   ├── theme/           # Material 3 Light/Dark theme & bundled typography
│       │   │   │   └── tools/           # All Image, PDF (incl. Watermark Studio & Links), Scanner & Utility screens
│       │   │   ├── update/              # GitHub Releases AppUpdateChecker
│       │   │   └── viewmodel/
│       │   └── res/                     # Adaptive launcher icons, 16 watermark fonts & strings
│       └── test/java/com/example/
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── gradlew
├── gradlew.bat
└── README.md
```

## Permissions & Privacy

- **100% On-Device Processing**: All image, PDF, scanner, and OCR operations run locally on your device. Your photos and documents are never uploaded anywhere.
- **Optional Update Check (`INTERNET`)**: Used solely to check the public GitHub Releases API (`Ayush9942/ImageConv`) for newer app versions and direct you to the official GitHub Releases download page when an update is available.
- **No Broad Media Storage Permissions**: Media and document picking relies on the zero-permission Android Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument` / `CreateDocument`).
- **Camera Permission (Runtime, Optional)**: Requested only when you tap **Camera Scan** inside the Document Scanner. You can also import existing photos without granting camera access.
- **Gallery Export**: Uses `MediaStore` with zero runtime permissions on Android 10+ (API 29+), and scoped `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) only when saving to Gallery on Android 8.0–9.

## Troubleshooting

- **Permission denied running `./gradlew` on Linux/macOS**: Run `chmod +x ./gradlew`.
- **Missing `debug.keystore` locally**: Run the `keytool` command listed in [Building Locally with Gradle](#building-locally-with-gradle).
- **Java version mismatch**: Ensure `JAVA_HOME` points to JDK 21.
- **SDK licenses**: Run `sdkmanager --licenses` locally if prompted.

## Developer

Developed by **Ayush Ranjan**

- **Telegram**: [@ayush9942](https://t.me/ayush9942)
- **App Releases Channel**: [t.me/Ayuuu_Release](https://t.me/Ayuuu_Release)
- **GitHub**: [@ayush9942](https://github.com/ayush9942)

## License

This project currently has no specified open-source license. All rights remain with the repository owner until a license is explicitly added.
