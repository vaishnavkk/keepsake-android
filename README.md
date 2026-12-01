# keepsake

A minimalist, 100% on-device Android photo gallery that curates real memories and hides clutter.

![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.03.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Android API](https://img.shields.io/badge/Android%20API-26%E2%80%9336-3DDC84?style=flat-square&logo=android&logoColor=white)
![ML Kit](https://img.shields.io/badge/ML%20Kit-On--Device%20Vision-FF6F00?style=flat-square&logo=google&logoColor=white)
![Version](https://img.shields.io/badge/Version-v1.0.4-C49A6C?style=flat-square)

---

## Highlights & Key Features

- **Memories-Only Front Page**: Automatically filters out screenshots, notes, documents, receipts, monitors/screens, wedding invitations, flyers, posters, and passport/ID photos so only real photos of **People**, **Animals**, and **Landscapes** appear—with a 1-tap toggle to switch to **All Photos**.
- **Memory Echo**: A 2-second auto-cycling hero card on the gallery front page that surfaces random verified happy moments and opens directly into a clean full-screen **Lightbox**.
- **100% On-Device AI Curation (Zero Cloud)**: Fast 2-stage ML cascade (EXIF real-camera check + parallel ML Kit Face Detection & Image Labeling + targeted OCR) running via `WorkManager` with delta-only scanning for new photos.
- **Daily & Weekend Memory Reminders**: Rich `BigPictureStyle` notifications via `MemoryReminderWorker` with a 14-day cooldown that deep-link straight to the selected photo in `LightboxScreen`.
- **Minimalist Design & Smooth Scrolling**:
  - Calibrated **Off-White** (`#FAF9F6`) and **Matte Dark** (`#141414`) exhibition themes with muted gold (`#C49A6C`) accents.
  - Dynamic **3–10 column** photo grid backed by OS pre-generated thumbnails (`ContentResolver.loadThumbnail` on API 29+ via `MediaStoreThumbnailFetcher`) and Coil disk/memory caching.
  - Custom Room-backed albums, per-photo tags, **"Not a good vibe"** suppression, and 1-tap Lightbox color presets with **Hold to Compare**.

---

## Screenshots

> Add phone screenshots under `docs/screenshots/` and replace the placeholders below with `![Screen](docs/screenshots/<name>.png)`.

| Gallery (Memories Only) | Albums | Lightbox | Settings |
| :---: | :---: | :---: | :---: |
| *Screenshot pending*<br>`docs/screenshots/gallery.png` | *Screenshot pending*<br>`docs/screenshots/albums.png` | *Screenshot pending*<br>`docs/screenshots/lightbox.png` | *Screenshot pending*<br>`docs/screenshots/settings.png` |

---

## Architecture & Tech Stack

- **Language & Build**: Kotlin `2.3.20`, Android Gradle Plugin `9.0.1`, Java `17` toolchain (`compileSdk 36`, `minSdk 26`, `targetSdk 36`).
- **UI**: Jetpack Compose (`androidx.compose:compose-bom:2026.03.01`), Material 3, Material Icons Extended, and Lifecycle ViewModel/Runtime Compose (`2.10.0`).
- **Persistence**: Room (`2.8.5`) with KSP (`2.3.6`) storing `PhotoMetaEntity`, custom albums, and album cross-refs (`KeepsakeDatabase.kt`, `KeepsakeDaos.kt`).
- **Background Work**: `WorkManager` (`2.11.0`) for `VibeIndexingWorker` (concurrent 3-photo batches, periodic idle/battery-friendly indexing, delta-only startup checks) and `MemoryReminderWorker`.
- **On-Device ML Kit**:
  - `com.google.mlkit:face-detection:16.1.7`
  - `com.google.mlkit:image-labeling:17.0.9`
  - `com.google.mlkit:text-recognition:16.0.1`
- **Image Loading & Metadata**: Coil (`2.7.0`) with custom `MediaStoreThumbnailFetcher` and `androidx.exifinterface:exifinterface:1.4.1`.
- **Release Optimization**: R8 minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and dedicated `proguard-rules.pro` keep rules for Room, ML Kit, WorkManager, and Coil.

---

## How the On-Device ML Pipeline Works

Classification in [`VibeClassifier.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeClassifier.kt) and [`VibeIndexingWorker.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeIndexingWorker.kt) runs in two fast stages so obvious clutter exits early without paying OCR cost:

```text
MediaStore Photo URI
  │
  ├─► EXIF Check (0ms): read TAG_MAKE / TAG_MODEL (hasCameraExif)
  │
  ▼
Stage 1 (384px downsampled bitmap)
  ├─► Parallel ML Kit: FaceDetection (PERFORMANCE_MODE_FAST) + ImageLabeling
  ├─► Luminance & Passport Geometry check (single centered straight-on face + uniform backdrop)
  └─► Early-Exit Gate:
        • Suppressed / non-memory folder (Screenshots, WhatsApp Documents, Screenrecords)
        • Disqualified label >= 0.55 confidence (Monitor, Screen, Receipt, Invitation, Poster, Font, etc.)
        • Extreme luminance (< 18 or > 245) or Passport/ID portrait
        ──► If triggered: skip OCR & mark as clutter immediately
  │
  ▼ (Passed Stage 1)
Stage 2 (720px sharper bitmap)
  ├─► Targeted ML Kit TextRecognition (OCR)
  └─► Cross-Verification Gate:
        • Disqualify if chars >= 12, blocks >= 2, textAreaRatio >= 0.04,
          or (!hasCameraExif && chars >= 6)
        • Otherwise compute vibeScore & tags (People, Solo, Friends, Happy, Animals, Landscape)
  │
  ▼
Room Persistence (PhotoMetaEntity)
  • Preserves userTags, isFavorite, isSuppressed, and lastRemindedAt across rescans
```

---

## Build & Run Locally

### Prerequisites
- Android Studio (with JDK 17 and Android SDK 36)
- Android device or emulator running API 26+ (Android 8.0+)

### 1. Clone & Build Debug
```powershell
git clone https://github.com/vaishnavkk/keepsake-android.git
cd keepsake-android
.\gradlew.bat testDebugUnitTest assembleDebug
```

Or open the project root directly in Android Studio and run the `app` configuration.

### 2. Local Release Signing (Optional)
Release builds in [`app/build.gradle.kts`](app/build.gradle.kts) read signing credentials from a local `keystore.properties` file in the repository root when present:

```properties
storeFile=your-release-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

Then build the minified, resource-shrunk release APK:
```powershell
.\gradlew.bat assembleRelease
```

> **Security Note:** `*.jks`, `*.keystore`, `keystore.properties`, `*.apk`, and `releases/` are explicitly listed in [`.gitignore`](.gitignore) and are never committed to version control.

---

## Testing & Privacy

- **Unit Tests (`21` passing tests)** across 4 test suites in `app/src/test/kotlin/com/keepsake/gallery/`:
  - `VibeClassifierTest` (`9` tests): cross-verification scoring, non-memory folder/label disqualification, OCR text/poster thresholds, passport geometry detection, monitor/screen filtering, and no-EXIF invitation filtering.
  - `KeepsakeRepositoryTest` (`6` tests): repository curation, suppression, and `Memories Only` eligibility rules.
  - `ReminderSchedulerTest` (`3` tests): reminder scheduling and cooldown behavior.
  - `KeepsakeUiStateTest` (`3` tests): gallery filtering and UI state transitions.
- **Strict On-Device Privacy**: All face detection, image labeling, text recognition, EXIF inspection, and Room indexing run 100% locally on your device. There are zero cloud uploads, zero telemetry/analytics SDKs, and no internet permissions required for core curation.
