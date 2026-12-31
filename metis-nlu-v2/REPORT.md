# METIS NLU v2 · local run

**Overall status — blocked before training.** No release decision. The personal CSV was supplied as a placeholder path and is unavailable. No model has been fitted or calibrated, and no held-out performance has been measured. The draft PR is for review of the pipeline.

## Gates

| Phase | Status | Evidence |
|---|---|---|
| Environment | Pending | NVIDIA driver detects 8,151 MiB |
| Data | Partial | Four repository sets and the slot draft screened. Personal set missing |
| Training | Blocked | Zero completed seeds |
| Calibration | Unrun | No temperature or thresholds fitted |
| Evaluation | Unrun | Zero attempts, zero retries. No accuracy, F1, confusion or safety results |
| Export and hosting | Locked | No artifacts, quantization, latency, account eligibility check, upload or deployment |

## Preview data

| Partition | Total | English | Hinglish | Unmarked | Synthetic | data.csv | train_pool_clean.csv |
|---|---:|---:|---:|---:|---:|---:|---:|
| Train | 8,800 | 5,252 | 3,464 | 84 | 8,699 | 40 | 61 |
| Dev | 1,050 | 565 | 485 | 0 | 1,050 | 0 | 0 |
| Draft slot review | 100 | 57 | 43 | 0 | 100 | 0 | 0 |

Each of the 20 non-UNKNOWN intents has 400 train, 50 dev and five independent slot review rows. UNKNOWN has 800 train and 50 dev rows. The data report and a deterministic 50-row sample are written under ignored `local/`. The draft awaits manual review.

The overlap filter rejected 130 source rows. Privacy, label and duplicate checks excluded 2,539 more. The final preview scan found zero remaining matches under the documented similarity rule and no shared synthetic family between train and dev. The result is provisional because personal examples were unavailable. The preview digest was `c078926820f7b68f5c92f49358d5d4c5e2829e7cb7030226c29afc53a22445c4`.

About 98.9% of training rows are synthetic. Imported rows supply intent targets only. Templated dev results may overestimate generalization, especially on speech errors, code switching, unseen names and ambiguous actions.

## Baseline provenance

The shipped Android model has a different hash and format from `ml/nlu_v1/model.json`. The shipped file SHA-256 is `46259fa5c95933f0afcceceb9d43f9d1fab200de0a1815f572ec9720a0158866`. The corpus specified by `ml/nlu_v1/heldout/run_baseline_v2.py` comprises 2,030 cleaned pool rows plus 484 selected-author rows. Recomputing document frequencies on those 2,514 inputs matched all 6,726 word features and 18,340 character features with zero vocabulary differences and zero IDF discrepancies above 0.000006. This is strong evidence for the vectorizer inputs. It does not independently prove the classifier labels or all tuning history.

The evaluation script checks each complete set against that corpus at scoring time. The 100-row AI-written file is a smoke test. No real-world personal estimate is available.
