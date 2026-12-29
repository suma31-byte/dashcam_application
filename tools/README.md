# tools/

Scripts for testing the pothole detector on a PC, so results are the same every run (unlike Video
Test in the app, where the exact frames sampled vary run to run — see the main README's Testing
section).

## Workflow

1. **Mark potholes once, per video** — run `mark_potholes.py` on a test video to record where the
   real potholes are. Do this once; the marks are reused by every model you benchmark afterwards.
2. **Test any model** — run `benchmark_model.py` against that video and a `.tflite` model to score
   it against those marks: true alerts, false alerts and missed potholes.

Keep test videos separate from videos used to train or fine-tune a model.
