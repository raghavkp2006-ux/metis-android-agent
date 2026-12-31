# METIS NLU v2 · 2,000-row pilot

**Review pending. Training disabled.** The configured personal file did not exist at build time. Four repository held-out files and the regenerated slot draft were screened by the checker. No normalized or near match survived in either split under the documented rule. This is not a completed five-set leakage check.

## Pilot composition

| Source | Rows |
|---|---:|
| Legacy data.csv | 307 |
| Legacy train_pool_clean.csv | 94 |
| Local Qwen3 whole sentences with reviewed edits and slot substitutions | 680 |
| Separately authored whole sentences with slot substitutions | 808 |
| MASSIVE | 35 |
| CLINC150 | 29 |
| Hinglish-TOP | 27 |
| PRESTO | 20 |
| **Total** | **2,000** |

All 2,000 normalized texts are unique. The former 890 head-and-tail rows have been removed. Qwen3 supplied 645 English and 35 Hinglish rows. The count includes reuse of reviewed wording with different slot values. Of 700 Romanised Hinglish rows, 493 were authored separately, 145 came from legacy sources and 27 from Hinglish-TOP. The remaining 1,300 rows are English. Each non-UNKNOWN intent has 33 Hinglish and 61 English examples. UNKNOWN has 40 and 80 respectively. No tags are missing. Short phrases can be ambiguous.

The 1,792 candidate train rows and 208 dev rows share no detected families. Dev includes 96 data.csv and 31 train_pool_clean.csv rows. The 1,211 groups link normalized and token-sorted neighbors at 87% similarity and slot-substituted sentence forms at 93%, transitively across sources. Other semantic paraphrases can escape detection. This split does not establish independence by author.

The pilot has 1,310 distinct forms after slot substitution, 41–120 per intent, with peak reuse of 30 and 758 distinct task or new_name values. It does not demonstrate 100 independent patterns for every intent. The archived compositional bank is excluded from these counts.

All rows have intent, language and slot annotations, including explicit empty lists. Imported annotations were reviewed by source reference. Synthetic annotations derive from reviewed forms. Automated checks cover required slots, span boundaries and label validity. All 2,495 spans aligned with MuRIL tokens and the longest sequence used 33 of 64 tokens. Semantic correctness still needs human review. The separate 100-row slot draft stays outside the pilot.

## Eligibility and rejection audit

| Legacy outcome | Rows |
|---|---:|
| Original rows | 2,770 |
| Held-out match before substitution | 130 |
| Held-out match after substitution | 0 |
| Duplicate after normalization | 2 |
| Empty | 0 |
| Unsupported intent | 0 |
| PII metadata flag | 0 |
| Identifier pattern | 0 |
| **Eligible** | **2,638** |

484 eligible legacy rows had names replaced. All 2,638 eligible legacy rows remain in the local pool, including 2,237 outside this pilot. The future scale check requires each eligible reference once across train and dev. The optional my_train.csv was absent. Name masking is specific to pinned inputs and cannot rule out indirect identifiers.

111 of 112 eligible direct public imports were used. During synthetic selection the builder skipped 38 duplicates, five overlaps and eight attempts above the reuse cap. See [provenance](data/SOURCES.md) and local/data_report.json for details.

## Verification and gates

Python 3.12.10, PyTorch 2.11.0+cu128, CUDA 12.8 and Transformers 4.57.6. The RTX 5050 Laptop GPU reports 8,123.75 MiB via CUDA and 8,151 MiB via nvidia-smi. The GPU matrix gate passed. The earlier MuRIL smoke test used inference only. All 15 tests pass. Pilot split digest is `c4cfc6852f25153321b243743c4de5f52328a2f8d8651f11e2739bc2ec49bb32`.

The shipped TF-IDF asset's full 6,726 word and 18,340 character vocabularies and IDFs matched the candidate 2,514-row training corpus to rounding tolerance. This is evidence for vectorizer inputs only. No training, dev tuning, held-out scoring, export, hosting or expansion to 50,000 rows occurred. No gate decision on model quality is possible.
