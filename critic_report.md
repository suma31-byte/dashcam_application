# Stage 7: Critic Review (round 3, post-edit)

- **Target (FeatureRange):** `README.md` (lines 1-363, full file — no separate DetailedRange)
- **Background:** `POTHOLE_DETECTION.md`
- **Standard:** `feature-spec-standard.md` (design, structural); style reviewed against its own persona vectors
- **Reviewers:** `egm-design`, `egm-structural`, `egm-style` (all completed)

**Framing note (carried forward):** `feature-spec-standard.md` is written for forward-looking proposals; `README.md` is an as-built overview. Both reviewers calibrated for this explicitly.

## egm-design

Verification note: nearly every specific numeric/behavioral claim checked against code was accurate this round (confidence thresholds, confirmation window, road band, `KnownPotholes` radii, `AdvanceWarnings` range, `CaptureSource` gating, model file presence, minSdk/targetSdk, `LogRedact` usage, and the backup/data-extraction XML confirming the self-reported Android-backup risk is still real, not stale). No Blockers.

**Majors:**

1. The Alternatives Rule gap on the model-sourcing decision (§4.1/§4.4/§9, lines 151, 218-231, 332-333) is honest but unresolved — this is the same item already tracked as §10's first open decision; noted as still-open previously-tracked debt, not a new discovery.
2. **New this round** — §9's licence table omits RDD2022, a training dataset `POTHOLE_DETECTION.md` discloses is in active use for in-house fine-tuning, with its own CC BY/CC BY-SA 4.0 attribution requirement. Given the document's own distribution-gate bar, this is a licence dependency at risk of being missed if README is the sign-off reference. Recommend adding it to §9 or §10 now.

**Nits:** the battery/thermal accepted-risk decision (§8) has no measurable trigger or review date, so it can only ever be revisited "on vibes" — recommend a concrete metric using existing `DetectionStats`/`FrameDetectionLoop` timing data; the screen-capture fallback (§2.1) is undocumented as one-way and session-sticky (5 consecutive decoder failures permanently switches to `PixelCopy` for the rest of the drive, verified in `FrameDetectionLoop.kt`) — a more specific case of the already-tracked "no degradation warning" gap; the advance-warning "same direction" check (§4.3) states qualitative language where the code has an exact 60° tolerance (`AdvanceWarnings.kt`), inconsistent precision next to the exact 45° figure in the same paragraph; both §8 accepted-risk entries have an owner but no expiry condition or forcing milestone, so "accept for now" risks becoming permanent by default.

## egm-structural

Heading hierarchy fully compliant this round — no skipped levels, numbering sequential and symmetric (H1 → ten H2s → H3 subsections where applicable). Both internal anchor links verified correct against the GitHub slug algorithm. All tables well-formed, both fenced code blocks close properly.

1. **Nit** — no dedicated Problem Statement/Goals & Non-Goals headers; expected document-type mismatch, not a process failure.
2. **Nit (would be Major under a literal reading)** — the Alternatives Rule isn't literally satisfied (§4.4, §9) but this reads as previously-tracked, deliberately-accepted debt the document itself labels as such, not a fresh discovery.
3. **Nit** — §9's table schema is misused by its own "(no formal alternatives evaluation)" row: inserting meta-commentary with placeholder cells into a table whose contract is "one row = one licensed item." This prose belongs in body text (e.g. §4.4 or §10), not a table row.
4. **Nit** — inconsistent cross-reference formatting: only 2 of ~11 "see section N" references are actual markdown anchor links (both in the top status callout); the rest are plain unlinked text despite valid, linkable anchors existing.
5. **Nit (label-naming only)** — the content required by "Risks & Mitigations" is present and unusually well done (§8/§10, with owners and explicit "Decision: accept this for now" framing); this is purely a vocabulary/heading-name mismatch against the standard, not a substantive gap.

No verdict-changing structural defects found.

## egm-style

Third review round and it shows: dry, factual tone throughout, no hyperbole/fluff found, and the "Decision: ... Owner: Suma K." / tracked-pointer caveat pattern is consistently well-calibrated — none flagged for DROP. The "Alternatives tried" framing (§4.4) and "no formal alternatives evaluation" row (§9) hold up with no regression. No Blockers or Majors — all Nits:

1. §4.1's Speed row opens with a minSdk restatement that duplicates facts already stated twice elsewhere (line 8, line 266) and is a non sequitur inside a row about inference speed.
2. "a few test devices" / "a few phones only" (§4.1, §8) is vaguer than the evidence on hand — the document names two devices two sentences later and a third in the linked dev notes; state the actual count or point to where the list lives.
3. "F1-confidence curve" (§4.2, line 181) is unglossed ML jargon, inconsistent with the document's practice of glossing specialist terms elsewhere (e.g. Novatek).
4. The camera's lack of command authentication is stated fully in §2.2 and then restated in different wording in §8 — synonym/content redundancy; keep the full explanation in §2.2 and cross-reference from §8 instead.
5. README calls the test hardware "boAt Dashcam F1 Pro" while `POTHOLE_DETECTION.md` calls it "boAt Hive F1 Pro" — worth confirming this is the same product and using one consistent name across both documents.

No rediscovered previously-tracked debt needed re-flagging; areas the commit log says were fixed in earlier rounds (stale tables, alternatives framing, accepted-risk records, licence owner, camera-auth explanation, phone-support scoping) were specifically checked and found intact.
