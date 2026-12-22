# Minimal Editor

An Android video editing app built with Kotlin and Jetpack Compose. It works fully offline. The user picks a video, trims it, changes its framing, optionally sets resolution or audio, and saves it to the gallery with a single **SAVE** button. Technical quality settings are not asked; the app analyzes the source video and decides them itself.

- **Ready APK:** `MinimalEditor.apk` (release, shrunk with R8, signed)
- **Package:** `com.buffy.minimaleditor`
- **Version:** 1.0.0 (versionCode 1)
- **Android:** minimum 8.0 (API 26), target API 35
- **APK SHA-256:** `0ee36d4347992cc6837ddc3be82ea074a76c76135dc26b7a808d04569c847713`

> The APK here is signed with a test/signing key produced in this work environment. To publish to Google Play, produce a `bundleRelease` with your own upload key (see below).

---

## 1. Features

### Home screen
- **Pick Video** card: opens Android's native photo/gallery picker (`PickVisualMedia`, VideoOnly).
- **Recent Edits**: thumbnails of the last 12 exports, with name, date, duration and resolution. Records are kept only on the device.
- Works offline; no account, subscription, cloud, ads, watermark or internet permission.

### Video editing screen
- **Preview:** real-time playback with ExoPlayer + `TextureView`; play/pause, mute/unmute and fullscreen. In fullscreen the system bars are hidden; back button or close button exits.
- **Trim:** thumbnail timeline, draggable start/end handles, live playhead, loop preview of the selected range, and `±1 s` fine-adjust buttons. Selection can be as short as 1 second (or the whole duration for very short videos). The original file is never written to.
- **Framing:** preset ratios: Original, 16:9, 9:16, 1:1, 4:5, Free. Fixed ratios support two-finger zoom (up to 8x) and pan; the preview frame shows exactly what will be exported. In **Free** mode the whole video is visible; corner handles resize the area, drag inside to move it.
- **Resolution:** default **Auto (Original)**. Optional: 480p, 720p HD, 1080p Full HD, 1440p, 2160p 4K. This is not an export wizard; no quality question is asked.
- **Audio:** Original audio, Mute, and a 0–200% volume slider. Preview audio and export audio are managed separately; the speaker button in preview affects only listening.

### Save and export
- Single **SAVE** button; nothing else needed.
- Shows percentage, progress bar, estimated remaining time and a **Cancel** button.
- Success screen shows file name, resolution, duration, size and method used. Buttons: **Open Video**, **Share**, **Show in Gallery**, **Close**.
- Output is saved to the **`Movies/MinimalEditor`** folder through Android MediaStore (`MinimalEdit_yyyyMMdd_HHmmss.mp4`). It is not saved to the app's private folder; it appears in the gallery and Files app.
- On error the user gets a clear Turkish message with **Retry / Cancel** options.

---

## 2. Automatic quality rules

The source is analyzed: visible resolution (rotation applied), rotation angle, duration, FPS, video bitrate, audio bitrate, channel count, sample rate, audio presence and MIME types.

| Source | Default output ("Auto (Original)") | Note |
|---|---|---|
| 1920x1080, original ratio | 1920x1080 | No upscale/downscale |
| 3840x2160, original ratio | 3840x2160 | No upscale/downscale |
| 1280x720, original ratio | 1280x720 | Not upscaled to 1080p |
| 1920x1080 -> 16:9 | 1920x1080 | Ratio already matches source |
| 1920x1080 -> 9:16 | 1080x1920 | Short side of source (1080) kept |
| 1920x1080 -> 1:1 | 1080x1080 | Short side of source kept |
| 1920x1080 -> 4:5 | 1080x1350 | Short side of source kept |
| 3840x2160 -> 9:16 | 2160x3840 | 4K source stays 4K |
| Free crop | Cropped real pixels (rounded to even) | No upscale |

- **FPS:** source FPS is kept (including fractional values like 29.97). If the device encoder does not support the source frame rate, Media3's safe fallback is used.
- **Video bitrate:** a high-quality target is used for H.264 (~0.10-0.12 bits/pixel/frame). If the source bitrate is high, the quality budget is kept and a small margin is added for the H.264 encoder. When output is smaller, the budget scales with output pixels. Total bitrate is capped at 150 Mbps.
- **Audio bitrate:** source audio bitrate is kept within AAC limits (mono 96-192 kbps, stereo 128-320 kbps; higher limit for multi-channel sources). If unknown, mono 128 kbps / stereo 192 kbps is used.
- **Audio channels / sample rate:** the source audio stream is kept; Media3 re-encodes using the source channel layout and sample rate. If the device AAC encoder does not support multi-channel audio, a fallback may apply.
- **Encoder:** Media3 produces MP4 + H.264 video + AAC audio by default. If the source has no audio or audio is muted, the output is silent.

If a resolution is chosen manually, the short side is set to the chosen value and the ratio is kept (e.g. 9:16 + 1080p -> 1080x1920; 16:9 + 720p -> 1280x720; 4:5 + 1080p -> 1080x1350).

---

## 3. Smart processing decisions

1. **Trim only (lossless stream copy):** if framing, resolution and audio are untouched and the trim start is within 50 ms of a keyframe, image and audio samples are **copied without decoding/re-encoding** using `MediaExtractor` + `MediaMuxer`. Original resolution, FPS, audio and codec streams are preserved. Rotation angle (`setOrientationHint`) is preserved. Success screen shows "Smart trim: original image and audio streams preserved." and recent edits show a "Smart trim" badge.
2. **Trim from the start, from another point:** if stream copy cannot align, Media3 Transformer's experimental trim optimization is enabled (single-asset MP4, start > 0). Only the short section from start to the first keyframe is re-encoded; the rest is copied. If optimization fails, export automatically falls back to normal full-precision encoding.
3. **Framing / resize:** Media3 effect chain: first `Crop` (normalized frame), then `Presentation` (full target resolution). Source FPS is kept. Output is encoded as H.264 VBR at the bitrate chosen by the planner; audio as AAC.
4. **Audio editing:** if Mute is selected, the audio stream is removed entirely. If a volume level is selected, `GainAudioProcessor` is applied on 16-bit PCM; audio bitrate is kept based on source. If nothing changes on the video side, Media3 may pass the video through without re-encoding.
5. **Safe save:** export is first written to a temp file in the app cache. On success it is copied to MediaStore (`IS_PENDING` -> completed). On cancel or error the temp file is deleted. The original video is never written to at any stage. Old temp files are cleaned on next launch.

On Android 10+ no storage permission is requested. On Android 8-9, `WRITE_EXTERNAL_STORAGE` is requested only when Save is pressed; if denied, an explanation is shown.

---

## 4. Architecture and file layout

```
minimal-editor/
├── MinimalEditor.apk                 # Ready signed release APK
├── README.md
├── build.sh                          # Build script without Android Studio
├── gradle.properties, settings.gradle.kts, build.gradle.kts
├── gradle/wrapper/                   # Gradle 8.9 wrapper
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/buffy/minimaleditor/
        │   │   ├── MainActivity.kt
        │   │   ├── MinimalEditorApp.kt        # Screen routing, picker, snackbar
        │   │   ├── model/Models.kt            # VideoInfo, EditorState, ExportPlan, ...
        │   │   ├── data/
        │   │   │   ├── VideoRepository.kt     # Source analysis, MediaStore save
        │   │   │   └── RecentStore.kt         # Local recent edits
        │   │   ├── media/
        │   │   │   ├── ExportPlanner.kt       # All automatic quality decisions (pure Kotlin)
        │   │   │   ├── StreamCopyTrimmer.kt   # Lossless trim (MediaExtractor + MediaMuxer)
        │   │   │   ├── VideoExporter.kt       # Media3 Transformer orchestration
        │   │   │   └── GainAudioProcessor.kt  # Volume level
        │   │   ├── viewmodel/EditorViewModel.kt
        │   │   └── ui/
        │   │       ├── theme/Theme.kt
        │   │       ├── HomeScreen.kt
        │   │       ├── EditorScreen.kt        # Editing screen + progress/success/error layers
        │   │       ├── PreviewPlayer.kt       # TextureView, framing matrix, fullscreen
        │   │       ├── Timeline.kt            # Thumbnail trim bar
        │   │       ├── Panels.kt              # Trim / Framing / Resolution / Audio panels
        │   │       ├── Components.kt
        │   │       ├── Thumbnails.kt
        │   │       └── IntentUtils.kt         # Open / Share / Show in Gallery
        │   └── res/                           # Theme, adaptive icon, texts
        └── test/java/.../ExportPlannerTest.kt # 16 JVM unit tests
```

Core versions used: AGP 8.7.3, Gradle 8.9, Kotlin 2.0.21, Compose BOM 2024.12.01, Media3 1.5.1, Coroutines 1.9.0. No extra image loading library; thumbnails are produced with `MediaMetadataRetriever`.

No screenshot reference reached the work area, so the described layout "large preview on top, control panel below" was implemented from scratch in dark theme with rounded corners, blue-purple accents and large icons.

---

## 5. Build

### Android Studio (recommended)
1. Open the `minimal-editor` folder with Android Studio Ladybug or newer.
2. Select JDK 17 and Android SDK 35 if needed.
3. Run `assembleDebug` or `assembleRelease`.

### Command line
Requirements: JDK 17+, Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`), `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./build.sh assembleDebug
```

Release signing (with environment variables):

```bash
export MINIMAL_EDITOR_KEYSTORE=/absolute/path/upload-keystore.jks
export MINIMAL_EDITOR_KEY_ALIAS=minimaleditor
export MINIMAL_EDITOR_STORE_PASSWORD='...'
export MINIMAL_EDITOR_KEY_PASSWORD='...'
./build.sh bundleRelease    # AAB for Play Store
./build.sh assembleRelease  # Signed APK
```

Without these variables the release output is unsigned. A Play Store upload must be an AAB signed with your own upload key; the test key in this repo is only for sideloading and is kept under `.work/` (covered by `.gitignore`).

### Termux note
On Termux the x86_64 `aapt2` binary of the Android SDK does not run, so `build.sh` automatically adds `-Pandroid.aapt2FromMavenOverride=...` if `$PREFIX/bin/aapt2` exists. There is no machine-specific path in `gradle.properties`. In this environment the build used Gradle 8.9 + JDK 21 + Android SDK 35.

---

## 6. Test status

### Checks run and passed automatically
- **16 JVM unit tests** (`ExportPlannerTest`): keeping 1080p/4K/720p source, not upscaling 720p to 1080p, FPS preservation, auto sizes for 9:16 / 1:1 / 4:5, manual sizes 480p/720p/1080p/2160p, audio mute/custom audio, audio bitrate limits, high-quality video bitrate, no upscale on free crop, framed crop staying within source bounds, smart-trim candidacy and NDC conversion. Result: **16/16 passed**.
- **Release build**: `assembleRelease` (Kotlin compile, R8 shrink, resource shrink, `lintVitalRelease`, packaging, signing) **successful**.
- **Debug build**: `assembleDebug` completed earlier; latest sources passed `testDebugUnitTest`.
- **APK signature**: `apksigner verify` -> `Verifies` (APK Signature Scheme v2).
- **Manifest / permissions**: `aapt2 dump badging` -> package `com.buffy.minimaleditor`, `targetSdkVersion 35`, label "Minimal Editor"; permissions only `WRITE_EXTERNAL_STORAGE (maxSdk 28)`, `READ_EXTERNAL_STORAGE (maxSdk 28)` and AndroidX's signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. **No internet or network permission.**
- **APK size:** ~1.7 MB (release, R8).

### Tests not runnable in this environment
There is no Android emulator, adb or physical device in this environment. The 10 scenarios below were **not run on a real device**. Media encode/decode, touch gestures, gallery save and share flows were verified only by code review and build; they are not marked as "working". Run the list below on a device before release.

| # | Scenario | How to try | Expected result |
|---|---|---|---|
| 1 | Pick video from gallery | Home -> Pick Video -> select a video | After "Preparing video", editing screen opens; duration and preview load |
| 2 | Correct display | Play/Pause, speaker button, fullscreen; try a video recorded vertically (rotation 90) | Image shows in correct orientation; controls work; system bars hidden in fullscreen |
| 3 | Trim start and end | Drag handles, use `±1 s` buttons | Unselected part is dimmed; preview loops inside selection; output duration equals selection |
| 4 | 16:9 and 9:16 framing | Framing -> 16:9, then 9:16; pinch zoom, pan | Preview frame ratio changes; 1080p source gives 1920x1080 for 16:9 and 1080x1920 for 9:16; framing does not slip |
| 5 | 720p and 1080p export | Resolution -> 720p HD, save; then 1080p Full HD, save | Output is 1280x720 then 1920x1080; file opens in gallery |
| 6 | Auto quality | Save a 720p source with no resolution selected; repeat with a 4K source | 720p source stays 1280x720; 4K source stays 3840x2160; no quality question appears |
| 7 | Mute audio | Audio -> Mute -> save; hear preview audio cut | Output is silent; no audio track; video quality unchanged |
| 8 | Save to gallery | Save -> success screen -> Show in Gallery | Video appears in gallery and under `Movies/MinimalEditor` as `MinimalEdit_...mp4` |
| 9 | Open in another app | Open Video and Share on success screen | Video opens in another player; share sheet attaches the video |
| 10 | Large file stability | Apply framing + trim on a long/4K video, save, try Cancel during processing | Progress and time update; UI does not freeze; on cancel no temp file remains, original untouched; if no 4K encoder, clear error + Retry |

Install: `adb install -r MinimalEditor.apk`

---

## 7. Known limits and notes

- **Stream copy alignment:** lossless trim is used only when the trim start is within 50 ms of a keyframe. Otherwise Media3 re-encodes for precise trim. This is not a bug; it is a correctness choice.
- **Media3 trim optimization is an experimental API** (`experimentalSetTrimOptimizationEnabled`). On failure the code automatically falls back to full encoding without optimization.
- **Device encoder limits:** 4K or high-FPS encoding may not be supported on every device. Media3 tries a fallback; if that also fails, the user is told to choose a lower resolution.
- **VFR sources:** for variable frame rate sources the target FPS is the single value read from source; the Media3 encoder may produce constant frame rate.
- **"Show in Gallery":** there is no standard intent on Android to open a specific video directly in the gallery app. The app tries known gallery packages (Google Photos, Samsung, Xiaomi, OPPO, OnePlus, Huawei, AOSP, etc.); if none accepts it, the app chooser opens.
- **Multi-channel audio:** if the device AAC encoder does not support more than 2 channels, Media3's fallback may apply.
- **R8 and runtime:** the release APK was shrunk with R8 and passed `lintVitalRelease`, but the R8-built version was not run on a device. If issues appear, build a release with `isMinifyEnabled = false` and compare on device.
- **Screenshot reference:** the screenshot mentioned in the message did not reach the work area; the design was built from the written spec.

---

## 8. Licenses

- AndroidX / Jetpack Compose / Media3 / ExoPlayer: Apache License 2.0
- Kotlin and kotlinx.coroutines: Apache License 2.0
- JUnit (tests only): Eclipse Public License 1.0
- No GPL/AGPL dependency and no closed-source media library.
