# Consolidated Review: README.md (round 3, post-edit)

This is a fresh review of `README.md` after the prior round's fixes were applied and committed (`46eb511`). Stages 5-8 completed with no failed reviewers; Stage 9 skipped (no implementation-plan section — `FeatureRange = 1..363`, `DetailedRange = N/A`).

Preflight: 2 text files (`README.md`, `POTHOLE_DETECTION.md`), 0 images, 0 attachments, all readable.

Method: reviewers independently spot-checked the underlying code rather than assuming prior reports were still accurate — `VisionVerifier.kt`, `ui/PotholeScreens.kt`, `app/build.gradle.kts`, `DashcamSettingsSync.kt`, `FrameDetectionLoop.kt`, `AdvanceWarnings.kt`, `AndroidManifest.xml`, the backup/data-extraction XML, `THIRD_PARTY_NOTICES.txt`, `models_archive/`, `assets/`, and a grep across `detect/` for the §4.2 constants.

## Intent Check (Stage 6 paraphrase, carried forward)

**What this proposes:** This document is a status/overview README for an existing (internal, not-yet-released) Android app, "boAt Dashcam Companion." It describes the current build end-to-end — features, architecture, source layout, pothole-detection model/rules/results, build/run steps, permissions, test methods, known limitations, third-party licences, and a backlog of open engineering/legal decisions. The explicit call to action: do not distribute outside boAt until the pothole model's licence situation is resolved with legal, and until section 10's open items are addressed.

**How the existing system works, per this document:** The phone opens exactly one RTSP/H.264 video stream from the dashcam over unauthenticated HTTP, decodes it for on-screen display, and separately feeds the same stream to a second decoder for analysis. A detection loop runs a quantized YOLO11n TFLite model over the bottom "road band" of each frame, requiring either two scoring hits in three checks above 0.50 or one hit above 0.65 (0.55 above 35 km/h) before a pothole is "confirmed" and alerted. Confirmed potholes are logged per-drive with phone GPS, deduplicated within a drive by box-tracking and across drives by GPS proximity/heading, and used to speak advance warnings on repeat approach. Dashcam control goes over the same unauthenticated Wi-Fi link. Optionally, pothole photos can be sent to Google Gemini or an internal Ollama server for a secondary classification opinion.

## Severity Summary

| Severity | Count | Affected file(s) |
|---|---|---|
| 🔴 Blocker | 0 | — |
| 🟡 Major | 9 | README.md (§2.1, §2.2, §4.2, §4.4, §4.5, §5, §8, §9, §10) |
| 🟢 Nit | 16 | README.md (§2.2, §3, §4.1, §4.2, §4.3, §8, §9, §10) |

No Blockers this round — all four reviewer stages confirm the document is internally coherent and its factual claims hold up against spot-checked code.

## Prioritized Findings

### 🟡 Majors

1. **§4.5 Ollama shown as an undifferentiated production option** (lines 237-238, 244-246), verified against `VisionVerifier.kt`/`ui/PotholeScreens.kt`: the README says Ollama is "internal testing only," but it's a plain radio-button choice in the production settings screen, with a placeholder hint leaking a literal internal office IP. *Action:* gate Ollama behind a build/debug flag, or correct the README's claim to match current placement. — `zoom_out_report.md`
2. **§4.2 self-contradiction on where constants live** (lines 169-179): states "exact constants... kept in POTHOLE_DETECTION.md, not duplicated here" immediately after a table that already lists every value — and `POTHOLE_DETECTION.md` doesn't contain this table at all. *Action:* drop the "not duplicated here" line, or actually move file/line references into `POTHOLE_DETECTION.md`. — `zoom_out_report.md`
3. **On-screen detection-failure warning doesn't cover the background-drive case** (lines 36-37, 73-75, 353-354): the proposed fix (an on-screen warning) can't fire when "Background drive" (screen off) is active — the document's own dominant failure scenario. *Action:* route the signal through `VoiceAlerts` or the persistent foreground-service notification instead (both already survive screen-off). — `zoom_out_report.md` (inventive-catalyst)
4. **Dev-server URL fallback has no release-build gate** (§5, lines 254-261), verified against `app/build.gradle.kts`: a release/signed APK built without a populated `local.properties` can silently ship pointed at the dev backend — no build-type branch, no fail-fast check. *Action:* gate the fallback by build type. — `zoom_out_report.md` (inventive-catalyst)
5. **§4.4 result-metric formulas unstated** (lines 205-216): "Detection rate 61.7%" / "Alert accuracy 60.9%" are reported from raw counts with no formula given, and these figures are load-bearing for §10's release targets. *Action:* state the formulas (or label them recall/precision) next to the table. — `comprehension_report.md`
6. **§8 vs §10 stream-resolution contradiction** (line 304 vs line 362): §8 states "the live stream is about 960 × 544" as fact, while §10 separately lists "Measure the live stream resolution" as outstanding — a reader can't tell if 960×544 is confirmed or a guess. *Action:* reconcile (state it's an estimate, or drop the §10 item if it's already measured). — `comprehension_report.md`
7. **"Potholes found" used as an unintroduced screen name** (lines 240, 242), and **three "PC"-adjacent test concepts conflated** (lines 200-203, 295-297 — Video Test / the linked "PC test stream" / the `review_potholes.py` "On a PC" scripts): both are first-reference/naming gaps that risk a reader conflating things the document itself says matter (which test path's data is/isn't used for live features). *Action:* name "Potholes found" at its first real introduction (§3 or §1); add one disambiguating clause distinguishing the three test paths. — `comprehension_report.md`
8. **`YiZhiHandshake`/`StreamCandidates` unglossed in §3** (line 133), notable given §2.2's "no command authentication" claim — a reader can't tell if this "handshake" bears on that claim. *Action:* add a short parenthetical gloss, consistent with this row's other entries. — `comprehension_report.md`
9. **RDD2022 training-dataset licence missing from §9** (new this round), cross-referenced against `POTHOLE_DETECTION.md`'s disclosure of in-house fine-tuning on "RDD2022 India" data under CC BY/CC BY-SA 4.0 (attribution required if used for training). Not yet shipped, so not a Blocker, but §9 is the document's licence sign-off reference and currently omits this dependency. *Action:* add an RDD2022 row to §9 (or a §10 bullet) now, before it becomes a shipped, unflagged dependency. — `critic_report.md` (design)

**Re-affirmed as previously-tracked, not new:** the Alternatives Rule gap on model-sourcing (no formal evaluation before shipping the YOLO-Pothole-Mapping weights) was independently rediscovered by three reviewers this round (zoom-out, design, structural) but is already tracked honestly in §9's own disclosure row and as §10's first open-decision bullet — no new action beyond what's already recorded.

### 🟢 Nits

- §3 "Source folders" class-roster rows go stale on every refactor; prefer one-line role descriptions. — `zoom_out_report.md`
- §8/§10 duplicate the same tracked items (Room migration, on-screen warning, vision-check privacy, token/key security) in two places — consider one canonical tracked-work list. — `zoom_out_report.md`
- No re-poll/confirmation after a dashcam setting change (§2.2) beyond the optimistic `Status` answer — `zoom_out_report.md` (inventive-catalyst)
- Intra-drive de-duplication doesn't reuse the already-tuned cross-drive GPS matcher (§4.3) — `zoom_out_report.md` (inventive-catalyst)
- §2.2's camera `/app/` API step is the one hand-waved step in an otherwise clear sequence — `comprehension_report.md`
- "G-sensor" (lines 36, 97), "boAt Unified App API" (lines 26, 117, 260) named repeatedly with no one-line gloss — `comprehension_report.md`
- "DetectionStats" (§10, lines 353-354) isn't listed in §3's `detect/` folder row alongside its collaborators — `comprehension_report.md`
- Screen-capture fallback (§2.1) is undocumented as one-way/session-sticky (5 consecutive decoder failures permanently switches to `PixelCopy` for the rest of the drive) — `critic_report.md` (design)
- Advance-warning "same direction" check (§4.3) stated qualitatively where the code has an exact 60° tolerance, inconsistent with the precise 45° figure two lines above — `critic_report.md` (design)
- §9's "(no formal alternatives evaluation)" row misuses the Item/Licence/Note table schema with meta-commentary and placeholder cells; move to body prose — `critic_report.md` (structural)
- Only 2 of ~11 "see section N" cross-references are actual markdown anchor links; the rest are plain text despite valid anchors existing — `critic_report.md` (structural)
- §4.1 Speed row opens with a minSdk restatement that duplicates facts already stated twice elsewhere and doesn't inform the speed figures that follow — `critic_report.md` (style)
- "a few test devices" / "a few phones only" (§4.1, §8) is vaguer than the evidence on hand (two devices are named two sentences later, a third in the linked dev notes) — `critic_report.md` (style)
- "F1-confidence curve" (§4.2, line 181) is unglossed jargon, inconsistent with the document's practice of glossing specialist terms elsewhere — `critic_report.md` (style)
- Camera command-authentication limitation is stated fully in §2.2 and then restated in different wording in §8 — cross-reference instead — `critic_report.md` (style)
- "boAt Dashcam F1 Pro" (README) vs. "boAt Hive F1 Pro" (`POTHOLE_DETECTION.md`) — confirm this is the same product and use one name consistently across both documents — `critic_report.md` (style)

**Calibrated down by Stage 8 (not recommended for action as originally worded):** the design critic's two suggestions to add a measurable metric/trigger and an expiry/milestone to the §8 accepted-risk entries are process/governance formality this as-built README doesn't need. If anything, a single clause naming who/what reports the triggering observation (e.g. "via user feedback or test-device logs") would close the gap without introducing a metrics or milestone-tracking regime. The heading-vocabulary mismatch ("Known limitations"/"Open decisions" vs. the standard's "Risks & Mitigations") was already self-calibrated by its own reviewer as a no-op — confirmed, no rename warranted. — `intermediate_zoom_out_report.md`

## Traceability Matrix

| Consolidated item | Source report | Original severity |
|---|---|---|
| Ollama production-exposure mismatch | zoom_out_report.md | Major |
| §4.2 constants self-contradiction | zoom_out_report.md | Major |
| On-screen warning vs. background-drive | zoom_out_report.md (inventive-catalyst) | Major |
| Dev-server URL fallback / release gating | zoom_out_report.md (inventive-catalyst) | Major |
| §4.4 metric formulas unstated | comprehension_report.md | Major |
| §8/§10 stream-resolution contradiction | comprehension_report.md | Major |
| "Potholes found" / "three PC concepts" naming | comprehension_report.md | Major (x2 merged) |
| YiZhiHandshake/StreamCandidates unglossed | comprehension_report.md | Major |
| RDD2022 licence gap | critic_report.md (design) | Major |
| Alternatives Rule gap (model sourcing) | zoom_out_report.md, critic_report.md (design, structural) | Major → re-affirmed previously-tracked |
| §3 class-roster staleness | zoom_out_report.md | Nit |
| §8/§10 duplicate tracking | zoom_out_report.md | Nit |
| No settings-change re-poll | zoom_out_report.md (inventive-catalyst) | Nit |
| Intra-drive dedup doesn't reuse GPS matcher | zoom_out_report.md (inventive-catalyst) | Nit |
| `/app/` API step undocumented | comprehension_report.md | Nit |
| G-sensor / boAt Unified App API unglossed | comprehension_report.md | Nit |
| DetectionStats missing from §3 | comprehension_report.md | Nit |
| Screen-capture fallback stickiness | critic_report.md (design) | Nit |
| "Same direction" precision mismatch | critic_report.md (design) | Nit |
| §9 table schema misuse | critic_report.md (structural) | Nit |
| Inconsistent cross-reference links | critic_report.md (structural) | Nit |
| minSdk redundant in Speed row | critic_report.md (style) | Nit |
| Vague device-count phrasing | critic_report.md (style) | Nit |
| "F1-confidence curve" jargon | critic_report.md (style) | Nit |
| Camera-auth restated §8 vs §2.2 | critic_report.md (style) | Nit |
| F1 Pro vs. Hive F1 Pro naming | critic_report.md (style) | Nit |
| Battery/thermal metric trigger (calibrated down) | critic_report.md (design) → intermediate_zoom_out_report.md | Nit → scope-creep caution |
| Accepted-risk expiry/milestone (calibrated down) | critic_report.md (design) → intermediate_zoom_out_report.md | Nit → scope-creep caution |
| Heading-vocabulary mismatch (no action) | critic_report.md (structural) → intermediate_zoom_out_report.md | Nit → confirmed no-op |
