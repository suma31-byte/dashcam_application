# Goldfish Annotated Review Report

Status: resolved

**Resolution (24 Dec 2026):** all 9 proposed fixes applied to `README.md`. The three escalated items were answered by the owner:
- Item 1: the README rules are intended. The code was restored to 2 of 3, 0.50 / 0.65 / 0.55 and the 600/1080 crop.
- Item 3: the 61.7 % result used `pothole_int8.tflite` with those default settings in Video Test, on 37 recorded videos.
- Item 4: the shipped model is the third-party YOLO-Pothole-Mapping model. `POTHOLE_DETECTION.md` was corrected.
- Also changed: Gradle JDK 17 note (section 5) and the 35 km/h rule (section 4.2), which applies to instant alerts only.

The text below is the report as written before these changes.

**Target:** `README.md` (full file, version saved 24 Dec 2026, 11:29)
**Findings source:** `consolidated_review_report.md` (28 items, written against the earlier README)
**Format:** classic, single file. Only `README.md` can be edited in this step.

| Result | Count | Items |
|---|---|---|
| ESCALATE (needs your knowledge) | 3 | 1, 3, 4 |
| PROPOSE FIX | 9 | 2, 5, 6, 8, 9, 18, 24, 25, 29 |
| CONTEST (already fixed in the updated README) | 17 | 7, 10, 11, 12, 13, 14, 15, 16, 17, 19, 20, 21, 22, 23, 26, 27, 28 |

Item 29 is new. Code paths are relative to `app/src/main/java/com/boat/dashcamcompanion/`.

## Needs your decision

### [Issue 1] [`egm-zoom-out`, `egm-design`] - Severity: Blocker
* **Affected Scope:** README.md:L153-L172 (4.2 Detection rules)
* **Discrepancy Description:** Detection rules do not match the working code.
* **Rationale:** The updated README explains the rules well, but the code still behaves differently.

| Setting | README | Working code |
|---|---|---|
| Hits needed out of 3 | 2 | 1 (`detect/PotholeConfirmer.kt:22`) |
| Alert limit | 0.50 | 0.60 (`detect/FrameDetectionLoop.kt:319`, `ui/DetectionOverlay.kt:88`) |
| Instant alert | 0.65 | 0.75 (`detect/FrameDetectionLoop.kt:317`) |
| Above 35 km/h | 0.55 | 0.65 (`detect/FrameDetectionLoop.kt:315`) |
| Road area | below 600/1080 | full frame (`detect/Detection.kt:23`) |

* ***AI Suggestion:*** ESCALATE
* ***Justification:*** The finding is accurate. Only the owner knows which side is intended, and the code is outside this step's edit scope.
* ***Proposed Edit:*** None in the README if it describes the intended rules; change the code to match instead. If the code is intended, rewrite section 4.2.

### [Issue 3] [`egm-zoom-out`, `egm-design`, `egm-style`] - Severity: Major
* **Affected Scope:** README.md:L194-L205 (4.4 current results)
* **Discrepancy Description:** The benchmark cannot be tied to a configuration.
* **Rationale:** The README now says the test used "the rules in 4.2". The working code does not have those rules, so this is true only if the test ran on an earlier build.
* ***AI Suggestion:*** ESCALATE
* ***Justification:*** Only the tester knows which build was used. The "recorded-video test, not a live drive" label resolves the other half of the finding.
* ***Proposed Edit:*** None until confirmed. If unknown, replace "with the rules in 4.2. Other settings were not recorded separately." with "Detection settings were not recorded."

### [Issue 4] [`egm-design`] - Severity: Major
* **Affected Scope:** README.md:L144 (4.1 Model)
* **Discrepancy Description:** The model's origin and licence are unclear.
* **Rationale:** The README now says the model is third-party and "not trained by boAt". `POTHOLE_DETECTION.md` still calls it fine-tuned, "trained on one 24-minute drive (486 labelled frames)".
* ***AI Suggestion:*** ESCALATE
* ***Justification:*** The files cannot show which is true.
* ***Proposed Edit:*** None in the README if it is right; correct `POTHOLE_DETECTION.md` instead.

## Proposed fixes

### [Issue 2] [`egm-zoom-out`, `egm-design`, `egm-comprehension`] - Severity: Blocker
* **Affected Scope:** README.md:L207-L216 (4.5 Vision check)
* **Discrepancy Description:** The README did not say pothole photos can go to Google.
* **Rationale:** This is now disclosed. One gap remains: the key requirement applies only to Gemini. If Ollama is selected, its server address has a default, so checks start without any key (`vision/VisionVerifier.kt`, `serverUrl`, `isConfigured`).
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** "Nothing is sent until a Gemini key is entered" is not true for Ollama.
* ***Proposed Edit:***
    * Location: `README.md` — 4.5, "Trigger" bullet
    * Change: append "If Ollama is selected instead, no key is needed: photos go to the configured server automatically."

### [Issue 5] [`egm-design`, `egm-structural`] - Severity: Major
* **Affected Scope:** README.md:L266-L273 (8. Known limitations)
* **Discrepancy Description:** Security and privacy risks are missing.
* **Rationale:** Section 2.3 now covers data leaving the phone. Risks on the phone and the camera are still not stated.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Developers and reviewers need these before release. The code fixes are separate work.
* ***Proposed Edit:***
    * Location: `README.md` — end of section 8
    * Change: add
      "- Security, to fix before release: the app writes camera replies to Logcat, including the camera's Wi-Fi password; login tokens and the Gemini key are in ordinary app preferences and are not excluded from Android backup.
      - Camera commands use plain HTTP and the app sends no login with them, so change the default Wi-Fi password."

### [Issue 6] [`egm-zoom-out`] - Severity: Major
* **Affected Scope:** README.md:L109-L113 (2.3 table)
* **Discrepancy Description:** Address lookup sends pothole coordinates to a public service.
* **Rationale:** Now disclosed, but the trigger is imprecise: lookup runs when a pothole report is opened and the pothole has no saved place name (`ui/PotholeScreens.kt:265`). Online map tiles are not listed (`ui/PotholeMap.kt:74`).
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** The table should state every route for location data.
* ***Proposed Edit:***
    * Location: `README.md` — 2.3 table, coordinates row, "When" cell
    * Change: "When a pothole report is opened and the pothole has no saved place name (always the case without `places.db`)"
    * Location: `README.md` — 2.3 table, new row
    * Change: "| Map area being viewed | OpenStreetMap tile servers | When the pothole map is open and tiles are not cached |"

### [Issue 8] [`egm-zoom-out`] - Severity: Major
* **Affected Scope:** README.md:L38-L39 (What a "drive" is)
* **Discrepancy Description:** A "drive" was never defined.
* **Rationale:** Now defined. A drive also ends when the video stream stops (`ui/LiveViewScreen.kt`, `driveActive`), and section 5 still ends at "open Live View" without saying to switch detection on.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** A developer following section 5 gets video but no detection.
* ***Proposed Edit:***
    * Location: `README.md` — line 39
    * Change: "you switch it off, leave Live View or the video stream stops."
    * Location: `README.md` — section 5, step 7
    * Change: append "Then switch on AI detection; it is off by default."

### [Issue 9] [`egm-zoom-out`, `egm-design`] - Severity: Major
* **Affected Scope:** README.md:L174-L192 (4.3)
* **Discrepancy Description:** De-duplication was described incorrectly.
* **Rationale:** Now described correctly. Its consequence is missing, and warnings are not limited to earlier drives: a pothole can also trigger one later in the same drive (`drive/AdvanceWarnings.kt`, `onLogged`, `SKIP_RECENT_MS` = 2 minutes).
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Duplicate records are visible to users and testers.
* ***Proposed Edit:***
    * Location: `README.md` — 4.3, "Within a drive" bullet
    * Change: append "GPS is not used here, so passing the same pothole twice in one drive creates two records."
    * Location: `README.md` — 4.3, "Advance warning" bullet
    * Change: append "A pothole logged more than 2 minutes earlier in the same drive also counts as known."

### [Issue 18] [`egm-inventive-catalyst`] - Severity: Major
* **Affected Scope:** README.md:L291 onward (10. Open decisions)
* **Discrepancy Description:** Live-stream resolution limits the pothole map.
* **Rationale:** An unproven product idea, so it belongs in open decisions.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** One line keeps the idea without committing to it.
* ***Proposed Edit:***
    * Location: `README.md` — end of section 10
    * Change: "- Whether analysing SD-card recordings after a drive finds more potholes than the live stream (compare footage first)."

### [Issue 24] [`egm-zoom-out`, `egm-design`] - Severity: Nit
* **Affected Scope:** README.md:L54-L55 (2.1 diagram), L126 (3. Source folders)
* **Discrepancy Description:** The default frame path is wrong.
* **Rationale:** The update made this less accurate. The second decoder is the default (`ui/LiveViewScreen.kt:661`, `USE_DECODER_FRAMES = true`), and the on-screen copy is the fallback. ImageReader is off by default (`stream/AnalysisFrameDecoder.kt:53`).
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** The README states the opposite of the code.
* ***Proposed Edit:***
    * Location: `README.md` — lines 54-55
    * Change: "▼  frames for detection: second decoder (AnalysisFrameDecoder) fed the same H.264 data;" and "│  falls back to copying the on-screen video if that decoder gives no frames"
    * Location: `README.md` — line 126
    * Change: "`AnalysisFrameDecoder` (optional)" becomes "`AnalysisFrameDecoder` (frames for detection)"

### [Issue 25] [`egm-zoom-out`, `egm-design`, `egm-structural`, `egm-style`] - Severity: Nit
* **Affected Scope:** README.md:L277-L287 (9. Third-party)
* **Discrepancy Description:** Licence table gaps.
* **Rationale:** osmdroid and links were added. The pothole-reporter link goes to `github.com/gauravsen`; the source files, `THIRD_PARTY_NOTICES.txt` and `POTHOLE_DETECTION.md` all give `github.com/coding-parrot/pothole-reporter`. It is also split into two rows whose descriptions differ from the notices file.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Attribution should point to the real source.
* ***Proposed Edit:***
    * Location: `README.md` — replace both pothole-reporter rows
    * Change: "| [pothole-reporter](https://github.com/coding-parrot/pothole-reporter) by Gaurav Sen – frame capture, frame quality check, multi-frame confirmation, de-duplication; ideas for the foreground service and report layout | MIT | See `THIRD_PARTY_NOTICES.txt` |"

### [Issue 29, new] [orchestrating session] - Severity: Major
* **Affected Scope:** README.md:L16, L151, L204-L205
* **Discrepancy Description:** The README sends readers to `POTHOLE_DETECTION.md` for experiments and fine-tuning results that are not there.
* **Rationale:** That file has training notes and speed measurements, but no settings experiments or fine-tuning results. The earlier README's "Tried without improvement" list was removed, so the record is now lost from both files.
* ***AI Suggestion:*** PROPOSE FIX
* ***Justification:*** Without the list, people may repeat failed experiments.
* ***Proposed Edit:***
    * Location: `README.md` — line 16
    * Change: "> Developer notes and speed measurements are in [POTHOLE_DETECTION.md](POTHOLE_DETECTION.md)."
    * Location: `README.md` — end of 4.1
    * Change: delete "Fine-tuned versions and their results are described in [POTHOLE_DETECTION.md](POTHOLE_DETECTION.md)."
    * Location: `README.md` — end of 4.4
    * Change: replace the second sentence with "Tried without improvement (figures not recorded here): INT8 vs FP32, input size 800, NMS 0.7, other score limits, confirmation rules, road-area and frame-quality changes, GPU, threads. Fine-tuning on our own small set of dashcam videos increased false alerts."

## Already fixed in the updated README

Suggestion for all of these: CONTEST. The findings were valid for the earlier version; the evidence is the current text.

| Item | Severity | Where it is now covered |
|---|---|---|
| 7. Test runs can feed real warnings | Major | 4.3 Limitations, section 10 (the code still does this) |
| 10. GPS source | Major | 4.3 |
| 11. Camera connection | Major | 2.2, section 3 `wifi/` |
| 12. Permissions | Major | Section 6 |
| 13. Setup steps | Major | Section 5 |
| 14. Testing instructions | Major | Section 7 (`RoadBandTest` depends on item 1) |
| 15. Unused models | Major | 4.1, section 10 (files still in `assets/`) |
| 16. Hidden detector failure | Major | 2.1, section 8 (the code still does this) |
| 17. One detection gives a permanent warning | Major | 4.3, section 10 |
| 19. Release target | Major | Section 10 |
| 20. "Accepted" versus "applied" | Major | 2.2 |
| 21. Broken link | Nit | Status note |
| 22. Link to `POTHOLE_DETECTION.md` | Nit | Status note, 4.4 (see item 29) |
| 23. Command table | Nit | 2.2 |
| 26. Stream resolution | Nit | Section 8 |
| 27. Logcat tag | Nit | Section 5 |
| 28. Small wording | Nit | Throughout |
