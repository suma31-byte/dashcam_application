# Stage 8: Intermediate Zoom Out Review (round 3, post-edit)

- **Target:** `README.md` (lines 1-363, full file)
- **Audits:** Stage 6 (`comprehension_report.md`) and Stage 7 (`critic_report.md`) findings, for scope creep against an as-built README
- **Reviewer:** `egm-zoom-out` (completed)

## Findings: risk of over-formalizing an as-built README

1. **Major** — critic_report.md's design-critic Nit recommending a concrete measurable trigger (via `DetectionStats`/`FrameDetectionLoop` timing) for the §8 battery/thermal accepted-risk entry. For an as-built status README this is scope creep — it turns a one-line accepted-risk note into an SLA/monitoring commitment the project doesn't have (no dashboard or alerting pipeline described anywhere else in the document). **Lighter alternative:** the existing qualitative trigger is already proportionate; at most, name who/what reports the observation (e.g. "via user feedback or test-device logs"), no metrics regime.
2. **Major** — critic_report.md's design-critic Nit that both §8 accepted-risk entries need an expiry condition/forcing milestone. Introducing milestone/expiry tracking is project-management ceremony that doesn't belong in README prose — it would add live-tracked dates that go stale the moment they pass, which the document (per the §8/§10 duplication already flagged in Stage 5) is already trying to avoid. **Lighter alternative:** the existing "Decision: accept this for now; revisit if X. Owner: Suma K." pattern already names the condition and the accountable person; expiry tracking belongs in an issue tracker, not here.
3. **Nit (caution, not a rejection)** — critic_report.md's structural finding 5 (heading-vocabulary mismatch vs. "Risks & Mitigations") is already self-calibrated and explicitly recommends no rename. Flagged only so it isn't later escalated: renaming "Known limitations"/"Open decisions" to match the standard's generic vocabulary would reduce clarity for no benefit. Confirmed as correctly scoped — no change recommended, and none should be.

No other Stage 6 or Stage 7 finding pushes toward unneeded process, new sections, formal alternatives-evaluation write-ups, or speculative abstractions.

## Findings confirmed as proportionate

**Stage 6 — all 9 findings proportionate.** Every finding asks for a one-line clarification, gloss, or wording fix to an already-present concept; none proposes a new section, process, or abstraction. One caution: the "three PC concepts" fix (finding 4) should stay a short disambiguating clause or rename, not grow into a dedicated glossary section.

**Stage 7 — proportionate findings:** the RDD2022 licence-table addition (one-row extension of an existing table, root-problem-aligned with the document's own distribution gate); the screen-capture-fallback and "same direction" degree-precision Nits (single-clause factual additions, no new mechanism); the Alternatives Rule gap and the missing-Problem-Statement-headers findings (both already self-calibrated by their reviewers as previously-tracked debt or expected document-type mismatch — correct restraint, no action implied beyond what's already tracked); the §9 table-misuse and inconsistent cross-reference-link findings (mechanical, cosmetic fixes using markdown syntax already used elsewhere in the document); all five style findings (redundancy/precision/consistency edits confined to existing sentences, including the camera-auth cross-reference fix, itself a simplicity win aligned with the anti-weeds principle).

## Summary

Of ~22 total findings across Stages 6-7, 2 recommendations (the battery/thermal metric trigger and the accepted-risk expiry/milestone suggestion) risk pulling the README toward governance formality it doesn't need and should be scaled back to the lighter alternatives given above. One structural finding (heading-vocabulary mismatch) already self-corrects and should stay a no-op. All remaining findings are proportionate — inline prose fixes, one-line glosses, or single-row table additions consistent with the document's existing level of detail.
