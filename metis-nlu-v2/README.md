# METIS joint NLU

This folder is an isolated Windows research project. Run all commands from this directory in PowerShell. Nothing copies a model into Android. Use Python 3.12 and an NVIDIA driver supporting CUDA 12.8.

## Commands

| Phase | PowerShell |
|---|---|
| 0 · Create environment and test GPU | `py -3.12 -m venv .venv && .\.venv\Scripts\python.exe -m pip install -r requirements.txt && .\.venv\Scripts\python.exe setup_gpu.py` |
| 1 · Build the review-only 2,000-row pilot | `.\.venv\Scripts\python.exe -m data.build` |
| 1b · Build and verify the separate 10,000-row corpus | `$env:METIS_PHRASES='C:\antigravity_projects\my_phrases.csv' ; .\.venv\Scripts\python.exe -m data.scale` |
| 2 · Train all seeds or resume | `.\.venv\Scripts\python.exe -m train.fit` |
| 3 · Select seed and calibrate on dev | `.\.venv\Scripts\python.exe -m train.calibrate` |
| 4 · Evaluate after reviewing the slot draft | `.\.venv\Scripts\python.exe -m eval.score --reviewed` |
| Tests | `.\.venv\Scripts\python.exe -m unittest discover -s tests -v` |

Use PowerShell 7 for the setup chain. This revision stops after phase 1. Neither data build creates the training readiness marker. Commands for phases 2 through 4 document the future workflow and are currently blocked. Phase 5 is locked pending the evaluation gate. No export or deployment command is active.

## Data boundaries

Place a UTF-8 CSV at `local/my_phrases.csv` or set `$env:METIS_PHRASES` to its full path. Supply 30–50 de-identified examples, with columns `text,intent,style`. The checker reads text and counts the optional author tag ai_claude for provenance. All such examples are AI-written and test-only. Evaluation needs a gold label from the shipped taxonomy. Replace contacts with invented aliases before providing the file. Never commit it.

Only the overlap checker reads held-out data during pilot preparation. The pilot can be reviewed with a missing personal file. In that case the report flags the missing screen and training remains disabled. The checker normalizes Unicode NFKC, case, punctuation and spaces. It checks exact and token-sorted text plus RapidFuzz normalized Indel similarity of at least 87/100 in either order. It filters legacy inputs before name substitution and repeats the check afterwards. Any surviving match aborts the build. These checks do not guarantee semantic separation.

Replacement names and family terms come from an independently written list in `data/localization.py`. The checker rejects retired aliases, unexpected person slots, reserved dev names anywhere in train, incompatible Hinglish hours and dayparts, and a spoken share under 75% of numeric Hinglish times. It limits date-first wording to half of Hinglish date slots. Legacy name substitutions use reviewed token positions, anchored to the two source file hashes. Changed inputs require fresh privacy review. No vocabulary allowlist or contact-intent exclusions apply. See [source licenses and transformations](data/SOURCES.md). The first build downloads checksum-pinned public sources. No personal examples go to model or dataset providers.

The pilot uses reviewed whole sentences and imported examples. The old head and tail generator is inactive. See [REPORT.md](REPORT.md) for source counts. Imported examples have per-reference intent and language checks and explicit slot annotations. Synthetic examples use typed substitutions. All spans count Unicode characters from zero with exclusive ends. Empty arrays mean there are no executable slots.

Before splitting, the builder links near matches across sources, including sentences with similar wording after replacing values with slot types. Each connected component stays in a single split. Dev selection prioritizes legacy data. The local eligible pool retains all screened legacy references. The scaled build calls `scale_inventory(eligible, train + dev)` to check their inclusion exactly once. The scale command requires all five test files and the pilot. It reads the approved pilot, fills the remaining corpus with eligible legacy rows and generated examples, then groups the combined corpus. The checker verifies both saved splits. MuRIL tokenization verifies alignment without training. See `local/scale10k/report.json`, `sample100.md`, `train.jsonl` and `dev.jsonl` in that directory. The original pilot remains separate. The pilot report checks for `C:\antigravity_projects\my_train.csv` by path only. If it appears, review the schema and screen for PII and overlap before incorporating any rows into train.

Inspect `local/sample100.md` and `local/slot_review.md`. The sample uses seed 271828 and excludes normalized texts from `local/previous_sample.jsonl` when present. Preserve the two prior samples together in that file to reproduce this review draw. The separate slot draft persists across builds. Correct its labels in `local/slot_review.jsonl` before rebuilding. Never use review examples or evaluation predictions to tune settings.

## Training and scoring

The trainer downloads the pinned public MuRIL revision anonymously unless a complete verified copy exists in `local/base/`. Runs live under `local/<split digest>/<seed>/<batch>/`. Each finished epoch records training loss, dev macro-F1 and dev non-O BIO token micro-F1. Early stopping uses the mean of these two F1 scores, with patience two and a ten-epoch limit. Re-running resumes from the last completed epoch. On CUDA OOM a seed restarts at batch 16. Preserve the local checkpoints and allow enough disk space for all three seeds.

Calibration selects the best dev run, fits scalar temperature by negative log likelihood, then maximizes dev macro-F1 within ordered threshold bands. Strict writes with dev errors are rejected at that operating point. Evaluation compares to the Android asset with the repository's model-only policy. All metrics use identical rows within a comparable set. A single baseline training match excludes the whole set from head-to-head metrics. The AI-written smoke test is reported separately.

Macro-F1 averages over labels present in gold. Confusion matrices follow the shipped order with truth in rows. A wrong action is an incorrect non-UNKNOWN prediction. A wrong write excludes reads. Destructive errors include wrong predictions of a strict intent and exact-span errors for a correctly predicted strict intent where slot gold exists. Slot F1 is micro-averaged over exact type and boundaries. The slot draft is supplementary. No TF-IDF slots are inferred. Negation and vague slices use style tags plus lexical heuristics in `eval/score.py`.

The gate requires improvement on every comparable set, zero destructive errors overall, and no increase in actions on either safety slice per comparable set. Missing comparisons or absent safety slices across the comparison fail closed. Results are local JSON with record numbers and label errors. Limit evaluation to one initial attempt and two dev-only revisions. Keep all attempt files. No held-out predictions may guide training or calibration.

## References

- [PyTorch CUDA wheels](https://pytorch.org/get-started/previous-versions/) and [mixed precision](https://docs.pytorch.org/docs/stable/amp.html)
- [MuRIL base](https://huggingface.co/google/muril-base-cased) and [fast tokenizer offsets](https://huggingface.co/docs/transformers/main_classes/tokenizer)
- [ZeroGPU requirements](https://huggingface.co/docs/hub/spaces-zerogpu) and [ONNX Runtime quantization](https://onnxruntime.ai/docs/performance/model-optimizations/quantization.html)
