# keepsake

A minimalist, 100% on-device Android photo gallery that curates real memories and hides clutter.

![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.03.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Android API](https://img.shields.io/badge/Android%20API-26%E2%80%9336-3DDC84?style=flat-square&logo=android&logoColor=white)
![ML Kit](https://img.shields.io/badge/ML%20Kit-On--Device%20Vision-FF6F00?style=flat-square&logo=google&logoColor=white)
![Version](https://img.shields.io/badge/Version-v1.0.6-C49A6C?style=flat-square)

---

## Highlights & Key Features

- **Strict Allowlist Memories-Only Front Page**: Only surfaces photos with a confirmed real human face, animal (`>= 0.72f`), or landscape (`>= 0.75f`)—strictly filtering out fruits, food, flowers, plants, products, screenshots, notes, documents, monitors, wedding invitations, posters, and passport/ID photos, with a 1-tap toggle to **All Photos**.
- **Memory Echo**: A 2-second auto-cycling hero card on the gallery front page surfacing random verified happy moments (penalizing blurry pocket shots via Laplacian variance) and opening straight into the full-screen **Lightbox**.
- **Self-Improving On-Device AI (Zero Cloud)**:
  - **Automatic First-Install Scan**: Starts indexing automatically as soon as media permission is granted.
  - **Two-Way Cross-Verification**: Pass 1 (`VibeIndexingWorker`) quickly populates the gallery; Pass 2 (`VibeVerificationWorker`) audits accepted photos with 768px OCR and rescues camera-EXIF false negatives using `PERFORMANCE_MODE_ACCURATE` at 640px.
  - **Periodic Refinement**: `VibeRefinementWorker` runs idle/battery-safe delta scans and re-evaluates random 20-photo batches (prioritizing borderline `0.40f..0.75f` and unverified items) without ever overwriting user tags, favorites, or suppressions.
- **Throwback-Only Memory Reminders**: Rich `BigPictureStyle` notifications via `MemoryReminderWorker` strictly enforcing a **14-day minimum photo age** (preferring 30+ day and 1+ year throwbacks) and a **14-day cooldown**, deep-linking directly to the photo in `LightboxScreen`.
- **Zero-Delay Fluidic UI & Instant Lightbox**:
  - Cold-start warmup of the first 30 grid thumbnails and 5 Memory Echo photos on `Dispatchers.IO`, plus `LazyGridState` scroll-ahead prefetching (next 24 + 6 above).
  - Hoisted `LazyGridState` (Gallery) and `LazyListState` (Albums) so tab switching is instant with zero scroll-position reset.
  - **0ms Lightbox Opening**: Grid thumbnail `MemoryCache.Key` handoff via `placeholderMemoryCacheKey`, `beyondViewportPageCount = 2`, spring scale+fade transition, single-tap chrome toggle, pinch/double-tap zoom, swipe-down-to-dismiss, and minimalist actions (**Back**, **Favorite**, **Not a Good Vibe**, **Add to Album**, **Edit / Filters** with **Hold to Compare**).
  - Calibrated **Off-White** (`#FAF9F6`) and **Matte Dark** (`#141414`) themes with muted gold (`#C49A6C`) accents and a **3–10 column** dynamic grid.

---

## Screenshots

> Add phone screenshots under `docs/screenshots/` and replace the placeholders below with `![Screen](docs/screenshots/<name>.png)`.

| Gallery (Memories Only) | Albums | Lightbox | Settings |
| :---: | :---: | :---: | :---: |
| *Screenshot pending*<br>`docs/screenshots/gallery.png` | *Screenshot pending*<br>`docs/screenshots/albums.png` | *Screenshot pending*<br>`docs/screenshots/lightbox.png` | *Screenshot pending*<br>`docs/screenshots/settings.png` |

---

## Architecture & Tech Stack

- **Language & Build**: Kotlin `2.3.20`, Android Gradle Plugin `9.0.1`, Java `17` toolchain (`compileSdk 36`, `minSdk 26`, `targetSdk 36`, `versionCode 7`, `versionName "1.0.6"`).
- **UI**: Jetpack Compose (`androidx.compose:compose-bom:2026.03.01`), Material 3, Material Icons Extended, and Lifecycle ViewModel/Runtime Compose (`2.10.0`).
- **Persistence**: Room (`2.8.5`) with KSP (`2.3.6`) at database `version = 2` (`MIGRATION_1_2` adding `verificationState`), storing `PhotoMetaEntity`, custom albums, and album cross-refs (`KeepsakeDatabase.kt`, `KeepsakeDaos.kt`).
- **Background Work**: `WorkManager` (`2.11.0`) orchestrating `VibeIndexingWorker`, `VibeVerificationWorker`, `VibeRefinementWorker`, and `MemoryReminderWorker`.
- **On-Device ML Kit**:
  - `com.google.mlkit:face-detection:16.1.7`
  - `com.google.mlkit:image-labeling:17.0.9`
  - `com.google.mlkit:text-recognition:16.0.1`
- **Image Loading & Metadata**: Coil (`2.7.0`) with custom `MediaStoreThumbnailFetcher` (`ContentResolver.loadThumbnail` on API 29+) and `androidx.exifinterface:exifinterface:1.4.1`.
- **Release Optimization**: R8 minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and dedicated `proguard-rules.pro` keep rules for Room, ML Kit, WorkManager workers, and Coil.

---

## How the On-Device ML Pipeline Works

Classification in [`VibeClassifier.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeClassifier.kt), [`VibeIndexingWorker.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeIndexingWorker.kt), [`VibeVerificationWorker.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeVerificationWorker.kt), and [`VibeRefinementWorker.kt`](app/src/main/kotlin/com/keepsake/gallery/ai/VibeRefinementWorker.kt) runs in three coordinated stages:

```text
MediaStore Photo URI
  │
  ├─► EXIF Check (0ms): read TAG_MAKE / TAG_MODEL (hasCameraExif)
  │
  ▼
Pass 1 — Fast Parallel Cascade (VibeIndexingWorker, 3-photo concurrent batches)
  ├─► Stage 1 (384px): Parallel FaceDetection (FAST) + ImageLabeling
  ├─► Sharpness (Laplacian variance), Luminance, & Passport Geometry check
  ├─► Early-Exit Gate:
  │     • Suppressed / non-memory folder (Screenshots, WhatsApp Documents, Screenrecords)
  │     • Disqualified label >= 0.55 (Monitor, Screen, Receipt, Invitation, Poster, Font)
  │     • Non-face object/food >= 0.55 (Fruit, Food, Dish, Flower, Plant, Product, Toy)
  │     • Strict Allowlist miss (must have Face OR Animal >= 0.72 OR Landscape >= 0.75)
  │     ──► If triggered: skip OCR & mark as clutter immediately
  └─► Stage 2 (720px, passed Stage 1 only): Targeted TextRecognition (OCR)
        • Disqualify if chars >= 10, blocks >= 2, textAreaRatio >= 0.04,
          or (!hasCameraExif && chars >= 5)
  │
  ▼
Pass 2 — Two-Way Cross-Verification (VibeVerificationWorker)
  ├─► Audit Accepted: 768px OCR + strict allowlist check (stops false positives)
  └─► Audit Rejected (hasCameraExif): 640px ACCURATE face detection + animal/landscape
        rescue (stops false negatives)
  │
  ▼
Periodic Refinement (VibeRefinementWorker, every 16h idle & battery-safe)
  └─► Delta scan new photos + re-evaluate 20 random borderline/unverified photos
  │
  ▼
Room Persistence (PhotoMetaEntity, verificationState = 0/1/2)
  • Strictly preserves userTags, isFavorite, isSuppressed, and lastRemindedAt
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

- **Unit Tests (`26` passing tests)** across 4 test suites in `app/src/test/kotlin/com/keepsake/gallery/`:
  - `VibeClassifierTest` (`12` tests): strict allowlist scoring, fruit/food/object rejection, OCR text/poster thresholds, passport geometry detection, monitor/screen filtering, no-EXIF invitation filtering, Pass-2 accurate-face rescue, and Laplacian sharpness blur penalty.
  - `KeepsakeRepositoryTest` (`8` tests): repository curation, suppression, `Memories Only` eligibility, throwback-only (`>= 14` days) reminder selection, and random refinement batch prioritization.
  - `ReminderSchedulerTest` (`3` tests): reminder scheduling and cooldown behavior.
  - `KeepsakeUiStateTest` (`3` tests): gallery filtering and UI state transitions.
- **Strict On-Device Privacy**: All face detection, image labeling, text recognition, EXIF inspection, sharpness analysis, and Room indexing run 100% locally on your device. There are zero cloud uploads, zero telemetry/analytics SDKs, and no internet permissions required for core curation.
