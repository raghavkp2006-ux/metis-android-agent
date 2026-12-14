# Model card

## Shipped model: METIS NLU v1 (21-class linear intent classifier)

| Item | Value |
| --- | --- |
| Status | **Enabled in production** as the rules-first fallback (`NluIntentClassifier.ML_FALLBACK_ENABLED = true`) |
| Artifact | `app/src/main/assets/nlu_intent_model.json` (format version 2), 5,167,307 bytes (4.93 MiB) |
| SHA-256 | `46259fa5c95933f0afcceceb9d43f9d1fab200de0a1815f572ec9720a0158866` |
| Introduced | commit `5f61f2c` (2026-11-01) |
| Runtime | Pure Kotlin (`app/src/main/java/dev/metis/agent/ml/NluIntentClassifier.kt`); no ML library, no network, no Android-specific inference API |
| Training data | 2,514 utterances across 21 classes: 2,030 audited synthetic/web-derived rows plus 484 campus-collected rows (see `docs/AUDIT_REPORT.md`) |

### Where it runs

`EnglishRules` always parses deterministically first. The model is consulted only when the rules return `UNKNOWN` and the utterance is not negated. A model prediction is accepted only when its top-class probability clears the tier threshold below and the label is not `UNKNOWN`; accepted intents then pass the guards in `EnglishRules.mlFallback` and go through the normal proposal, confirmation and policy path. The model never executes an action on its own.

### Classes, tiers and thresholds

Threshold order in code: uncalibrated (0.50) → destructive (0.80) → read (0.24) → write (0.35).

| Class | Tier | Accept threshold |
| --- | --- | --- |
| `CHECK_CALENDAR`, `CHECK_TASKS`, `PERSON_COMMITMENTS`, `PLAN_DAY`, `PROJECT_STATUS`, `WHAT_SHOULD_I_DO` | Read | 0.24 |
| `CREATE_TASK`, `CREATE_REMINDER`, `CREATE_PROMISE`, `REFLECTION` | Write | 0.35 |
| `CHECK_MEMORY` | Read, uncalibrated | 0.50 |
| `CREATE_ALARM`, `CREATE_TIMER`, `CALL_PERSON`, `SEND_MESSAGE` | Write, uncalibrated | 0.50 |
| `COMPLETE_TASK`, `DELETE_TASK`, `POSTPONE_TASK`, `PRIORITIZE_TASK`, `RENAME_TASK` | Destructive / forbidden write | 0.80 |
| `UNKNOWN` | Reject | never accepted |

The 21 model labels map to 19 app intents: `RENAME_TASK` and `PRIORITIZE_TASK` → `UPDATE_TASK`, `PERSON_COMMITMENTS` → `WHAT_DID_I_PROMISE`, `PROJECT_STATUS` → `CHECK_TASKS`; the rest map 1:1 (`mapModelLabel`).

### Features and hyperparameters

Values read from the packaged asset's `settings` block and the Kotlin reader:

- Word TF-IDF, 1–2 grams, `min_df = 2`: 6,726 features.
- Character TF-IDF, 2–5 grams, `min_df = 5`: 18,340 features.
- Raw term count × smoothed idf, L2-normalised independently per channel.
- Multinomial logistic regression: `C = 20`, `class_weight = balanced`, `random_state = 2026`.
- Inference: linear scores + softmax over 21 classes.

### Evaluation

Source: [`ml/nlu_v1/heldout/BASELINE_REPORT_V2.md`](ml/nlu_v1/heldout/BASELINE_REPORT_V2.md). Offline Python evaluation on frozen CSVs; not an on-device measurement.

| System / split | Accuracy | Macro-F1 | False actions | Forbidden-tier errors | Accept rate |
| --- | ---: | ---: | ---: | ---: | ---: |
| Model, human test (128 rows, argmax) | 96.09% | 0.9607 | 4/128 (3.12%) | 2 | 96.88% |
| Model, human test (τ = 0.24) | 96.88% | 0.9704 | 3/128 (2.34%) | 1 | 96.09% |
| Rules only, human test | 8.59% | 0.0492 | 0/128 | 0 | 2.34% |
| Hybrid (rules first, τ = 0.24), human test | 96.88% | 0.9704 | 3/128 (2.34%) | 1 | 96.09% |
| Model, AI-written smoke test (100 rows, τ = 0.24) | 82.00% | 0.8799 | 7/100 (7.00%) | 0 | 94.00% |
| Tuning set (445 rows, τ = 0.24) | — | — | 4/445 (0.90%) | 0 | 92.13% |

Supporting figures from the same report: 97.53% tuning accuracy / 0.9758 macro-F1 at `C = 20` (argmax); 0 of 120 valid human commands missed at τ = 0.24; the AI-written set covers only the five later-added intents and is explicitly an optimistic upper bound, never merged with the human results.

### Limits and known risks

1. **Fallback only.** Deterministic rules win; the model sees only residual utterances. Anything both reject stays `UNKNOWN`.
2. **Shipped thresholds differ from the evaluated threshold.** The report calibrates a single τ = 0.24. Production raises writes to 0.35, uncalibrated actions to 0.50 and destructive writes to 0.80; those tiers are covered by JVM tests, not by a fresh holdout evaluation. The 0.80 tier is documented only in code (chosen from 40 held-out positives at 92.5% coverage) and no report reproduces that figure.
3. **Thin evaluation base.** One 128-row human test from a single held-out author; training data is largely synthetic; there is no independent evaluation. All reported scores are offline and indicative.
4. **Entities are not modelled.** Intent only. Entities are extracted by regex after prediction, so missing or malformed entities lead to clarification or refusal.
5. **Guards trade recall for safety.** Interrogative writes, compound read-plus-action destructive commands, retrospective promise/reminder statements and noun-phrase memory queries during rename are dropped even when the model is confident.
6. **No device cost measurements.** On-device latency, peak RAM, battery, cold start and installed-size impact are unmeasured; the asset itself adds 4.93 MiB.
7. **Artifact reproducibility is unverified.** No training or export script for the shipped asset is checked in. `ml/nlu_v1/model.json` is an older 16-class artifact and the report's SHA-256 manifest covers that file, not this asset. Behaviour is pinned by `NluModelParityTest` against `app/src/test/assets/nlu_reference_predictions.json`.
8. **Language scope.** English and Romanized Hindi/Hinglish only, as represented in the data; other languages were not evaluated.
9. **Privacy.** The asset stores n-gram vocabularies and weights, not raw utterances. The vocabulary includes ordinary words and first names that appeared in training text.
10. **Graceful degradation.** A missing or corrupt asset, or an inference exception, silently disables the fallback and the app continues with rules only (`missingOrCorruptAssetFallsBackGracefully`).
11. **High confidence is not permission.** Every write still needs the existing confirmation and policy gates; destructive suggestions always require an explicit confirmation step.

### Verification

- `app/src/test/java/dev/metis/agent/ml/NluFallbackIntegrationTest.kt` — threshold tiers, guards, confirmation and graceful degradation.
- `app/src/test/java/dev/metis/agent/ml/NluModelParityTest.kt` — Kotlin probabilities against Python reference predictions.
- `:app:testDebugUnitTest` runs both in CI and locally.

## Legacy and historical models

Legacy ML through V16 is retired and archived in [`archive/legacy_ml/`](archive/legacy_ml/README.md) (index: [`docs/ml_legacy/LEGACY_MODEL_INDEX.md`](docs/ml_legacy/LEGACY_MODEL_INDEX.md)). It is not shipped or enabled. The Phase 15 reports (V4–V16) are historical experiments, not current capabilities.

`ml/nlu_v1/model.json` is an obsolete 16-class development artifact kept for the earlier baseline report; the app does not load it.
