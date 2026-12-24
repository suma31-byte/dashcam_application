# boAt Dashcam Companion

Android app (Kotlin, Jetpack Compose) for boAt dashcams. It lets drivers watch and control their
dashcam from the phone, manage its recordings, and get warned about potholes ahead, detected on the
phone by an on-device AI model.

- Package: `com.boat.dashcamcompanion`
- minSdk 26 (Android 8.0), targetSdk / compileSdk 34
- Build: Android Studio with JDK 17
- Tested with: boAt Dashcam F1 Pro (Novatek-based camera — Novatek is the chip maker whose firmware defines the camera's command API)

> **Status: internal development build. Do not distribute outside boAt** until the pothole model's
> source and licence are settled (see [section 9](#9-third-party-code-data-and-licences)).
> Licence owner: Suma K. Target: settle the model licence (YOLO-Pothole-Mapping weights, no licence
> stated) and the Ultralytics AGPL-3.0 question with legal before any build is shared outside boAt.
> Pothole detection is experimental (see
> [4.4 Pothole detection – current results](#44-pothole-detection--current-results)).
> Developer notes and speed measurements are in [POTHOLE_DETECTION.md](POTHOLE_DETECTION.md).

---

## 1. Features

| Area | What it does |
|---|---|
| Login (optional) | boAt account login with mobile or email OTP (boAt Unified App API) |
| Add device | Finds the dashcam's Wi-Fi hotspot and connects to it from inside the app (Android 10+) |
| Live view | Plays the dashcam's live video with speed, GPS and pothole overlays, full screen and picture-in-picture |
| Camera controls | Start/stop recording, take a photo, microphone on/off, switch front/rear camera |
| Dashcam settings | Video resolution, loop recording, audio, G-sensor |
| SD card | List, download, delete and format the dashcam's SD card; storage used/free |
| System | Firmware version, time sync with the phone, factory reset, Wi-Fi name and password |
| Recordings | Phone recordings and dashcam SD files; cut a clip by start/end time; save to the phone's gallery |
| Pothole detection | On-device AI on the live video during a drive; confirmed potholes are saved with GPS, photo and time |
| Pothole alerts | Notification and voice ("Pothole ahead") for new potholes; advance warning for potholes known from earlier drives |
| Collision alert | Popup when the dashcam reports an impact (G-sensor) |
| Background drive | Detection keeps running with the screen off (foreground service) |
| Video test | Runs pothole detection on a recorded video file, for testing |

**What a "drive" is:** a drive starts when you switch on AI detection in Live View, and ends when
you switch it off, leave Live View or the video stream stops. Each drive has its own pothole list, photos and trip numbers.

---

## 2. Architecture

### 2.1 Live video and pothole detection

```text
Dashcam (192.168.1.254)
   │  one RTSP stream, H.264 over TCP
   ▼
RtspH264Client ──► MediaCodec decoder ──► Live view Surface (screen)
                                         (BackgroundSurfaceSink when the screen is off)
   │
   ▼  frames for detection: second decoder (AnalysisFrameDecoder) fed the same H.264 data;
   │  falls back to copying the on-screen video if that decoder gives no frames
FrameDetectionLoop  (off the UI thread, one frame at a time, no backlog)
   ├─ FrameQuality / LowLightEnhancer   skip unusable frames, brighten dark ones
   ├─ TflitePotholeDetector             YOLO11n TFLite (INT8 default, FP32 optional)
   ├─ PotholeConfirmer                  multi-frame confirmation (rules in 4.2)
   └─ PotholeEventLog                   tracking within a drive: one pothole = one event
            │
            ├─► PotholeAlerts (notification)   VoiceAlerts ("Pothole ahead")
            ├─► potholes.json / CSV + photos (per drive)
            └─► KnownPotholes (GPS match across drives) ─► AdvanceWarnings
```

Rules:
- The app opens only **one** stream from the camera.
- The detection loop takes the next frame only after the previous one is processed, so slow
  phones check fewer frames instead of building a queue.
- A failed frame or inference error is skipped and logged, and the live video keeps playing.
  **Limitation:** the screen does not yet show when detection has stopped working, so a broken
  detector looks the same as a clear road (tracked as an open decision, see section 10).

### 2.2 Dashcam connection and control

Connection sequence:
1. The phone joins the camera's Wi-Fi hotspot (in-app connection needs Android 10+; on older
   phones, join it in Android settings).
2. The app binds to that Wi-Fi network and opens the camera's `/app/` API, which the F1 Pro needs
   before its video opens.
3. Live video starts over RTSP; camera commands use the Novatek command API.

Camera commands are HTTP GET requests:
`http://192.168.1.254/?custom=1&cmd=<cmd>[&par=<value>][&str=<text>]`.
The full list is in `dashcam/DashcamControl.kt`, `dashcam/DashcamApi.kt` and
`dashcam/DashcamSettingsSync.kt`. Main ones:

| Command | Use |
|---|---|
| 3014 / 3030 | Read current settings / the camera's resolution list |
| 2001 / 2002 / 2007 | Recording on/off / video resolution / audio |
| 2017, 1001 | Take a photo (while recording / not recording) |
| 3010 / 3011 | Format SD card / factory reset |
| TCP port 3333 | Camera pushes GPS and collision (G-sensor) events |

The camera answers each command with XML; `<Status>0</Status>` means the camera **accepted** the
command. The app does not confirm that a setting change was actually applied: the camera's
read-back (3014) can stay stale for a while, so the app relies on the `Status` answer (as the
official boAt app does).

The camera firmware has no command authentication (anyone on the camera's Wi-Fi can send commands,
including format and factory reset). This is a limitation of the camera, not the app; changing the
default Wi-Fi password is the only protection.

### 2.3 Network and data leaving the phone

- The app binds to the dashcam's Wi-Fi to reach the camera. That Wi-Fi has no internet.
- `InternetConnection` sends internet requests over a network that has internet access
  (mobile data or another Wi-Fi), so they work while connected to the camera.
- A low-latency Wi-Fi lock is held during live view to reduce stream stalls.

| Data sent | To | When |
|---|---|---|
| Phone number / email, OTP, tokens | boAt Unified App API | Login, profile, account deletion |
| Pothole GPS coordinates | `nominatim.openstreetmap.org` (address lookup) | When a pothole report is opened and the pothole has no saved place name (always the case without `places.db`, the offline place-name database — see section 5) |
| Map area being viewed | OpenStreetMap tile servers | When the pothole map is open and tiles are not cached |
| Pothole photos (full frame preferred) | **Google Gemini** (default) or a local Ollama server | Optional vision check; to Google only on request unless automatic upload is switched on – see 4.5 |

---

## 3. Source folders

All code is under `app/src/main/java/com/boat/dashcamcompanion/`.

| Folder | Contents |
|---|---|
| `account/` | `BoatAuth` – OTP login, tokens, refresh, profile, delete account |
| `dashcam/` | `DashcamApi` (HTTP commands, file list, downloads), `DashcamControl` (record, mic, photo, SD, reset, GPS/collision socket), `DashcamSettingsSync` (resolution etc.), `DashcamWifiConnect`, `DashcamBluetooth` |
| `wifi/` | Wi-Fi helpers used to find and join the dashcam hotspot |
| `stream/` | `RtspH264Client`, `AnalysisFrameDecoder` (frames for detection), `BackgroundSurfaceSink`, `VideoFileFrameSource` (video test), `YuvToBitmap`, `RtpTimestampScheduler`, `StreamCandidates` / `YiZhiHandshake` (camera start-up and stream address discovery; not authentication), `H264Utils`, `SdpParser` |
| `detect/` | `FrameDetectionLoop`, `TflitePotholeDetector`, `PotholeDetector` (detector interface), `PotholeConfirmer`, `PotholeEventLog`, `PotholeJson`, `FrameQuality`, `LowLightEnhancer`, `Detection`, `FrameSource`, `CaptureSource` (marks which source a sighting came from — see 4.3) |
| `drive/` | `DriveService` (foreground service), `LocationTracker`, `VideoGpsReader`, `KnownPotholes`, `AdvanceWarnings`, `PotholeAlerts`, `VoiceAlerts`, `AlertSettings`, `TripRecorder` |
| `record/` | `Mp4Recorder`, `Mp4Clips`, `ClipExporter` (cut clips without re-encoding), `PhoneStorage` (save to gallery), `RecordFormat`, `GpsLogger`, `StreamRecorder` |
| `vision/` | `VisionVerifier` – optional second check of pothole photos (see 4.5) |
| `geo/` | `OfflineGeocoder` – road/area/city names offline from `assets/places.db` |
| `net/` | `InternetConnection`, `LogRedact` (masks secrets in logs) |
| `data/` | `AppStores` – saved dashcams |
| `ui/` | Compose screens: onboarding, home, add device, live view, recordings, clip editor, dashcam settings, potholes, map, video test, popups, theme |

---

## 4. Pothole detection

### 4.1 Model

| Item | Value |
|---|---|
| Model shipped | YOLO11n, single class `pothole` – third-party model "YOLO-Pothole-Mapping" (GitHub: Abhishek7281), not trained by boAt |
| Files used | `app/src/main/assets/pothole_int8.tflite` (default, ~3 MB) and `pothole_fp32.tflite` (~10 MB). To try FP32, turn off **Use INT8 model** in Video Test. |
| Other models | Older and experimental models are kept in `models_archive/` in the project root. They are not used by the app or packaged in the APK. |
| Input | 640 × 640 (read from the model file) |
| Runtime | TensorFlow Lite (now called LiteRT) on the phone, CPU (4 threads); no internet needed |
| Speed | Requires Android 8.0+ (minSdk 26); actual speed depends on the phone's processor and has only been measured on a few test devices (see section 8). Measured examples: ~490 ms per check (about 2 per second) on an OPPO test phone, ~246 ms (about 4 per second) on a vivo V2334. Slower phones check fewer frames, so they may miss more potholes at high speed. |

boAt's own fine-tuned versions are not shipped.

### 4.2 Detection rules

A **hit** is a box from the model scoring at least 0.25 that matches a box (overlap or nearby
centre) in the previous checks. A pothole is **confirmed** and alerted when:
- it has hits in **2 of the last 3 checks** and a score of at least **0.50**, or
- a single box scores **0.65** or more (**0.55** or more from 35 km/h): confirmed at once.

Only confirmed boxes are drawn on screen (red).

| Setting | Value |
|---|---|
| Lowest score / box merge (NMS) | 0.25 / 0.45 |
| Alert limit | 0.50 |
| Instant / high-speed limit | 0.65 / 0.55 |
| Confirmation | 2 of 3 |
| Road area checked | bottom strip of the frame, from row 600 down to row 1080 of a 1080-row frame (tested by `RoadBandTest`) |
| Check interval (minimum) | 250 ms |

Each new or fine-tuned model needs its own alert limit, taken from its F1-confidence curve.

### 4.3 Locations, de-duplication and warnings

- **GPS source:** saved pothole positions use the **phone's GPS**. The dashcam's own GPS (port
  3333) is used for the live speed display. GPS read from the video overlay (`VideoGpsReader`) is
  used only in Video Test.
- **Position accuracy:** the saved position is where the vehicle was when the pothole was confirmed;
  the pothole itself is a few metres further ahead (not measured).
- **Within a drive:** `PotholeEventLog` tracks boxes across frames so one pothole is one event.
  GPS is not used here, so passing the same pothole twice in one drive creates two records.
- **Across drives:** `KnownPotholes` treats a new pothole as the same one if it is within 12 m
  with a known direction of travel (less than 45° apart), otherwise within 5 m. A repeat sighting
  updates the record ("seen on N drives").
- **Advance warning:** `AdvanceWarnings` speaks a warning when a known pothole is up to 150 m
  ahead, within 25° of the direction of travel, and was logged in the same direction; once per
  approach. A pothole logged more than 2 minutes earlier in the same drive also counts as known.
- **Storage:** per drive, `potholes.json`, a CSV and a photo per pothole, in the app's storage.

Limitations: a pothole confirmed once is used for warnings (no expiry or "not a pothole"
feedback yet). Only potholes from live dashcam drives are used for advance warnings and repeat
sightings; ones from Video Test or the [PC test stream](POTHOLE_DETECTION.md#testing-without-a-road) are saved but never used
(`detect/CaptureSource.kt`).

### 4.4 Pothole detection – current results

**Recorded-video test, not a live drive.** 37 recorded videos (phone and dashcam), 154 real
potholes counted by hand, detections counted in the app's Video Test. Model: GitHub YOLO11n INT8
with the rules in 4.2. These are the default settings.

| Found | False alerts | Missed | Detection rate | Alert accuracy |
|---|---|---|---|---|
| 95 | 61 | 59 | 61.7 % | 60.9 % |

Detection rate = found / real potholes (recall). Alert accuracy = found / (found + false alerts)
(precision).

About 39 % (4 in 10) of alerts were false, so warnings from a single sighting are an open risk; see
section 10.

**Alternatives tried (informal exploration, not a decision record — no figures were kept for any of
these):**
- INT8 vs FP32
- input size 800
- NMS 0.7
- other score limits
- confirmation rules
- road-area and frame-quality changes
- GPU
- threads
- fine-tuning on our own small set of dashcam videos (reported to increase false alerts, not
  measured)

None were recorded as an improvement.

### 4.5 Vision check (optional)

`VisionVerifier` can send pothole photos (the full frame is preferred) to a vision model for a
second opinion: damage type, size, description, or "not road damage".
- **Providers:** Google Gemini (default, production) or a local Ollama server on the office network
  (internal testing only — not a production option, see below).
- **Gemini, on request:** with a Gemini key entered, photos are sent when the user taps a check
  button in Potholes found (the pothole list screen) or in a pothole report.
- **Gemini, automatic upload: off by default**, even after a key is entered. The user must switch on
  "Upload each new pothole photo to Google automatically" in Potholes found → Settings. The
  automatic setting of earlier app versions is ignored, so it is off after an update too.
- **Ollama:** an internal engineering convenience for testing on the office network, not intended
  for production or end-user builds. If selected, no key is needed and new photos go to the
  configured server automatically.
- Photos may show other vehicles, people and number plates, and are linked to GPS positions
  (privacy review tracked in section 10).

---

## 5. Build and run

1. Open the `DashcamCompanion` folder in Android Studio. Set the Gradle JDK to 17 (the bundled
   Java 21 fails to build this project), then sync Gradle.
2. `local.properties` (in the project root, **never commit it**; it is listed in `.gitignore`):
   ```properties
   sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   # Optional. If missing, the boAt dev server is used:
   boat.unifiedUrl=https://dev-unified-api.boat-lifestyle.com/v1
   ```
3. Model files `pothole_int8.tflite` and `pothole_fp32.tflite` must be in `app/src/main/assets/`.
4. Optional: `app/src/main/assets/places.db` for offline place names. It is not in this
   repository; it is built from OpenStreetMap with `tools/build_place_db.py` (kept with the team's
   test tools). Without it, the app uses online address lookup (see 2.3).
5. Build → Rebuild Project, then run on a phone (Android 8.0+).
6. Login is optional for using the dashcam features.
7. Connect to the dashcam: Home → Add device, or join the camera's Wi-Fi (factory default password
   `12345678`; change it in Settings → Connectivity) and open Live View.
   Then switch on AI detection; it is off by default.

Useful Logcat tags: `DashcamControl`, `DashcamSettings`, `RtspH264Client` (stream stats every 5 s).

---

## 6. Permissions

| Permission | Why |
|---|---|
| Location (fine) | GPS for speed and pothole positions |
| Nearby Wi-Fi devices / Wi-Fi state | Find and connect to the dashcam hotspot |
| Foreground service (location), wake lock | Keep a drive running while the screen is off |
| Notifications | Pothole and drive notifications |
| Bluetooth (connect) | Dashcam Bluetooth status |
| WRITE_EXTERNAL_STORAGE (Android 9 and older only) | Save videos/photos to the public folder |

---

## 7. Testing

- **Unit tests:** `app/src/test/` (e.g. `RoadBandTest`). Run with `gradlew test`.
- **In the app:** Video Test ("Test with a video file") runs the same detection on a recorded
  video. Counts can differ by about ±1 between runs because the phone checks ~2 frames per second
  and the exact frames vary; test each video 2–3 times.
- **On a PC (same result every run):** `review_potholes.py` and `score_potholes.py` run the model
  with the app's rules and report true alerts, false alerts and missed potholes. They are not in
  this repository; they are kept in the team's `testing_model` folder.
- Video Test = recorded video in the app; PC test stream = the app's live view fed from a PC (see
  POTHOLE_DETECTION.md); review_potholes.py = offline scoring on a PC, not using the app.
- Keep test videos separate from training videos.

---

## 8. Known limitations

- Misses small and far-away potholes; the live stream is estimated at about 960 × 544 (see section 10).
- False alerts on manholes, speed breakers, road patches, shadows and wet patches (the release
  targets in section 10 depend on reducing this).
- No vehicle-path (driving lane) check beyond the road-area crop.
- Pothole history is stored as JSON/CSV files, not a database (a Room migration is tracked in
  section 10).
- No on-screen warning when detection stops working (see 2.1; tracked in section 10).
- Tested with the F1 Pro dashcam and a few phones only.
- Battery/thermal: a drive runs continuous inference, GPS and a wake lock for as long as AI
  detection is on, with no battery-level or thermal-throttling awareness. Decision: accept this for
  now; revisit if real-world drives show excess battery drain or overheating. Owner: Suma K.
- Privacy: opening a pothole report with no saved place name sends its GPS coordinate to
  `nominatim.openstreetmap.org` automatically, with no separate opt-in (unlike the Gemini vision
  check, see 4.5). Decision: accept this for now; revisit alongside the vision-check privacy review
  in section 10. Owner: Suma K.
- Security, to fix before release: login tokens and the Gemini key are in ordinary app preferences
  and are not excluded from Android backup. (Passwords, tokens and keys are masked in Logcat by
  `net/LogRedact.kt`; use it for any new log line that prints a request or reply.)
- Camera commands use plain HTTP and the app sends no login with them, so change the default Wi-Fi
  password.

---

## 9. Third-party code, data and licences

| Item | Licence | Note |
|---|---|---|
| [Ultralytics YOLO](https://github.com/ultralytics/ultralytics) (YOLO11n architecture, export) | AGPL-3.0 | A commercial release may need an Ultralytics Enterprise licence – **check with legal** |
| [YOLO-Pothole-Mapping](https://github.com/Abhishek7281/YOLO-Pothole-Mapping) model weights | **No licence stated** | Internal testing only until usage rights are confirmed |
| *(no formal alternatives evaluation)* | — | No other models or licences were formally evaluated before shipping this one; it was the model already available and working when pothole detection was added. The licence gap above is being resolved with legal, not retroactively justified by an alternatives study. |
| RDD2022 India dataset (used only for in-house fine-tuning experiments, not shipped) | CC BY-SA 4.0 | Attribution needed if a model trained on it ships |
| [pothole-reporter](https://github.com/coding-parrot/pothole-reporter) by Gaurav Sen – frame capture, frame quality check, multi-frame confirmation, de-duplication; ideas for the foreground service and report layout | MIT | See `THIRD_PARTY_NOTICES.txt` |
| [OpenStreetMap](https://www.openstreetmap.org/copyright) data (`places.db`, map) | ODbL | Attribution required |
| [osmdroid](https://github.com/osmdroid/osmdroid) (map view) | Apache-2.0 | |
| ML Kit text recognition, TensorFlow Lite, AndroidX | Google terms / Apache-2.0 | |

---

## 10. Open decisions

- Which pothole model ships, its licence, and **provisional release targets** (for example:
  detection rate ≥ 75 % and alert accuracy ≥ 80 % on videos not used for training). These targets
  are aspirational against the current measured 61.7 % / 60.9 % (section 4.4); reaching them will
  likely need a different training set or model, not just threshold tuning. Owner: Suma K.
- Vision check: default provider.
- Warn only after a second sighting or a positive vision check.
- Move pothole history to Room; add expiry and "not a pothole" feedback.
- Raise targetSdk to the Play Store's current requirement (API 36) before publishing.
- Whether analysing SD-card recordings after a drive finds more potholes than the live stream
  (compare footage first).
- Warn by voice or in the drive notification when detection stops, so it also works with the
  screen off, using the frame-rate/inference-time stats (`DetectionStats`) already computed in
  `FrameDetectionLoop`.
- Bring the detection settings back into one settings file; they are currently spread over five
  files.
- Vision check privacy: blur faces and number plates before upload, confirm Gemini's data
  retention, and get privacy approval before release.
- Exclude login tokens and the Gemini key from Android backup, and move them out of plain app
  preferences (see section 8).
- Test on low-end, mid-range and high-end phones and record the speed for each.
- Measure the live stream resolution.
- Hide the Ollama option in release builds and remove the internal IP from its hint.
- Make release builds use the production server URL, never the dev fallback.
