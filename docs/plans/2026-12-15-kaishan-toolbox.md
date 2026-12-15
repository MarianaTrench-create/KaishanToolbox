# Kaishan Toolbox Implementation Plan

> **For agentic workers:** Execute task-by-task and record verification evidence before committing.

**Goal:** Deliver a working offline Android toolbox implementing all 18 functions from the course feature plan, verified on a vivo V1981A (Android 12), documented and published under Apache-2.0 on GitHub.

**Architecture:** Single-module Kotlin + Jetpack Compose app. Pure algorithms live in `core/` and are covered by JVM tests; Android-heavy processors live in `tools/`; screens compose file pickers, processors and export actions.

**Tech Stack:** AGP 9.5.0, Kotlin 2.4.21, Compose BOM 2026.09.00, OpenCV, ML Kit, PDFBox Android, POI on Android 5.2.5-4, Zip4j, Commons Compress, Junrar, ZXing, AndroidX Media3 Transformer.

**Spec:** `docs/architecture.md`

## Global Constraints

- `applicationId = "com.kaishantoolbox.app"`, `minSdk = 29`, `compileSdk = 37`, `targetSdk = 36`.
- No remote upload, no account, no analytics and no unnecessary permissions.
- All user-facing strings are Simplified Chinese; code identifiers and comments are English.
- Every feature must have a reachable entry on the home screen and must not crash on missing/invalid input.
- All destructive file operations write new outputs; source files are never overwritten.

### Task 1: Repository and build foundation

**Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew*`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `KaishanApplication.kt`, `MainActivity.kt`, theme and resource files.

**Interfaces:** Produces a debug APK that launches an empty Material 3 home shell.

1. Generate/use Gradle 9.8.2 wrapper.
2. Configure Android, Compose, packaging, release minification and lint.
3. Add FileProvider and app resources.
4. Run `testDebugUnitTest assembleDebug`; commit.

### Task 2: Business contracts with failing tests first

**Files:** `core/CompressionMath.kt`, `core/VideoBitrateCalculator.kt`, `core/IdPhotoSpec.kt`, `core/PageRangeParser.kt`, `core/ArchivePathPolicy.kt`, `core/BatchNamer.kt`, `core/FormulaNormalizer.kt`, `core/DocumentGeometry.kt`.

1. Write JUnit tests for aspect-preserving resize, target KB scaling, video bitrate floor, ID-photo pixel sizes, page range parsing, path traversal rejection, batch names, formula LaTeX conversion and OpenCV contour corner ordering.
2. Run tests and confirm the missing implementations fail.
3. Implement minimal production logic until tests pass.
4. Run the full unit suite and commit.

### Task 3: Library-backed processors and export

**Files:** `core/ImageOps.kt`, `core/ExportStore.kt`, `core/PdfProcessor.kt`, `core/OfficePdfConverter.kt`, `core/ArchiveProcessor.kt`, `core/VideoCompressor.kt`, `core/MlKitProcessors.kt`, `core/QrCodec.kt`.

1. Image ops: OpenCV document contour/warp, CLAHE/threshold, HSV + inpaint worksheet restoration, GrabCut and ML Kit portrait segmentation, Gaussian blur/mosaic, plus standard Canvas composition for stitch/split/watermark/editor and Bitmap compression.
2. Export store: write Downloads/KaishanToolbox via MediaStore, share/open helpers and temporary camera files.
3. PDF: PDFBox for image→PDF, merge, split/extract, reorder, delete, rotate, annotations and searchable PDF; PDFRenderer/PdfDocument for rasterization and compression.
4. Office: POI Android reads DOCX/XLSX/PPTX; TXT/HTML read directly; PDFBox emits paginated PDF.
5. Archives: Zip4j password ZIP, Commons Compress 7Z/TAR/GZIP, Junrar, XZ; security wrapper rejects traversal.
6. Video: Media3 Transformer transcode to bitrate-limited H.264/AAC MP4.
7. ML Kit: OCR, barcode scanning, selfie segmentation; ZXing QR generation.
8. Compile and add device tests for processors; commit.

### Task 4: 18 tool screens and home navigation

**Files:** `ui/App.kt`, `ui/components/*`, `ui/screens/HomeScreen.kt`, `DocumentScanScreen.kt`, `OcrScreen.kt`, `ImageToolScreens.kt`, `PdfScreens.kt`, `OfficeScreen.kt`, `ArchiveScreen.kt`, `BatchScreen.kt`, `VideoScreen.kt`, `QrScreen.kt`.

1. Home grid lists all 18 tools by the five categories and supports search.
2. Each screen provides selection/capture, parameters, progress, result/error state and save/share action.
3. Add BackHandler and safe area handling.
4. Compile, install on vivo V1981A, launch and capture logcat evidence; commit.

### Task 5: Verification and polish

1. Run `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`.
2. Run connected device tests/smoke checks; record actual results and limitations.
3. Fix crashes or lint/build errors and re-run full checks.
4. Create app icon, README screenshots and user guide.

### Task 6: Open-source repository publication

**Files:** `README.md`, `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`, `NOTICE`, `.github/workflows/android.yml`, issue/PR templates, `docs/test-report.md`, sample outputs and release APK.

1. Update course workspace docs with implementation facts and evidence (outside the GitHub repo).
2. Verify repository tree contains no personal/course files or secrets.
3. Commit, create public GitHub repository `KaishanToolbox`, push `main`, create tag `v1.0.0` and Release with APK and checksums.
4. Verify remote URL, release asset and CI workflow.

