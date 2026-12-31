# METIS joint NLU

This folder is an isolated Windows research project. Run all commands from this directory in PowerShell. Nothing copies a model into Android. Use Python 3.12 and an NVIDIA driver supporting CUDA 12.8.

## Commands

| Phase | PowerShell |
|---|---|
| 0 · Create environment and test GPU | `py -3.12 -m venv .venv && .\.venv\Scripts\python.exe -m pip install -r requirements.txt && .\.venv\Scripts\python.exe setup_gpu.py` |
| 1 · Preview without personal data | `.\.venv\Scripts\python.exe -m data.build --preview` |
| 1 · Build and verify all splits | `.\.venv\Scripts\python.exe -m data.build` |
| 2 · Train all seeds or resume | `.\.venv\Scripts\python.exe -m train.fit` |
| 3 · Select seed and calibrate on dev | `.\.venv\Scripts\python.exe -m train.calibrate` |
| 4 · Evaluate after reviewing the slot draft | `.\.venv\Scripts\python.exe -m eval.score --reviewed` |
| Tests | `.\.venv\Scripts\python.exe -m unittest discover -s tests -v` |

Use PowerShell 7 for the setup chain. Phase 5 is locked pending the evaluation gate. No export or deployment command is active.

## Data boundaries

Place a UTF-8 CSV at `local/my_phrases.csv` or set `$env:METIS_PHRASES` to its full path. Supply 30–50 de-identified examples, with columns `text,intent,style`. The checker needs only the text column. Evaluation needs a gold label from the shipped taxonomy. Replace contacts with invented aliases before providing the file. Never commit it.

The preview also screens the personal file if present. A preview always invalidates the ready marker. The checker normalizes Unicode NFKC, case, punctuation and spaces, then checks exact and token-sorted text, plus RapidFuzz normalized Indel similarity of at least 87/100 in either ordering. This detects many near duplicates without guaranteeing semantic separation. It filters candidates before selection and aborts if any match survives. The four repository sets, the personal set and the independent slot draft are excluded from both train and dev. The slot draft is retained across builds for manual corrections. Rebuild after corrections.

Synthetic dev uses two distinct template families per intent. Imported rows are train-only, allowlisted by vocabulary and filtered by metadata. No names are drawn from contacts. Legacy span labels are absent and ignored during slot training. Synthetic spans use zero-based Unicode offsets with an exclusive end. The supervision for a rejected command is UNKNOWN with no slots. Language tags are heuristics. The imported examples without an explicit language tag remain unmarked.

Inspect `local/data_report.json`, `local/sample50.md` and `local/slot_review.md`. Correct any draft span errors in `local/slot_review.jsonl` before the final build. Only use `--reviewed` after manual verification. Omitting the flag skips slot evaluation. Never use review examples to refine the generator, hyperparameters or thresholds.

## Training and scoring

The trainer downloads the pinned public MuRIL revision anonymously unless a complete verified copy exists in `local/base/`. Runs live under `local/<split digest>/<seed>/<batch>/`. Each finished epoch records training loss, dev macro-F1 and dev non-O BIO token micro-F1. Early stopping uses the mean of these two F1 scores, with patience two and a ten-epoch limit. Re-running resumes from the last completed epoch. On CUDA OOM a seed restarts at batch 16. Preserve the local checkpoints and allow enough disk space for all three seeds.

Calibration selects the best dev run, fits scalar temperature by negative log likelihood, then maximizes dev macro-F1 within ordered threshold bands. Strict writes with dev errors are rejected at that operating point. Evaluation compares to the Android asset with the repository's model-only policy. All metrics use identical rows within a comparable set. A single baseline training match excludes the whole set from head-to-head metrics. The AI-written smoke test is reported separately.

Macro-F1 averages over labels present in gold. Confusion matrices follow the shipped order with truth in rows. A wrong action is an incorrect non-UNKNOWN prediction. A wrong write excludes reads. Destructive errors include wrong predictions of a strict intent and exact-span errors for a correctly predicted strict intent where slot gold exists. Slot F1 is micro-averaged over exact type and boundaries. The slot draft is supplementary. No TF-IDF slots are inferred. Negation and vague slices use style tags plus lexical heuristics in `eval/score.py`.

The gate requires improvement on every comparable set, zero destructive errors overall, and no increase in actions on either safety slice per comparable set. Missing comparisons or absent safety slices across the comparison fail closed. Results are local JSON with record numbers and label errors. Limit evaluation to one initial attempt and two dev-only revisions. Keep all attempt files. No held-out predictions may guide training or calibration.

## References

- [PyTorch CUDA wheels](https://pytorch.org/get-started/previous-versions/) and [mixed precision](https://docs.pytorch.org/docs/stable/amp.html)
- [MuRIL base](https://huggingface.co/google/muril-base-cased) and [fast tokenizer offsets](https://huggingface.co/docs/transformers/main_classes/tokenizer)
- [ZeroGPU requirements](https://huggingface.co/docs/hub/spaces-zerogpu) and [ONNX Runtime quantization](https://onnxruntime.ai/docs/performance/model-optimizations/quantization.html)
