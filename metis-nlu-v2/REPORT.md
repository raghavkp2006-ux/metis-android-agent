# METIS NLU v2 · 2,000-row pilot

**Review pending. Training disabled.** The configured personal file did not exist at build time. Four repository held-out files and the separate slot draft were screened by the checker. No normalized or near match survived in either split under the documented rule. This is not a completed five-set leakage check.

## Pilot composition

| Source | Rows |
|---|---:|
| Legacy data.csv | 307 |
| Legacy train_pool_clean.csv | 94 |
| Local Qwen3 whole sentences with reviewed edits and slot substitutions | 669 |
| Separately authored whole sentences with slot substitutions | 820 |
| MASSIVE | 35 |
| CLINC150 | 29 |
| Hinglish-TOP | 27 |
| PRESTO | 19 |
| **Total** | **2,000** |

All 2,000 normalized texts are unique. The former 890 head-and-tail rows have been removed. Qwen3 supplied 641 English and 28 Hinglish rows. The count includes reuse of reviewed wording with different slot values. Of 700 Romanised Hinglish rows, 500 were authored separately, 145 came from legacy sources and 27 from Hinglish-TOP. The remaining 1,300 rows are English. Each non-UNKNOWN intent has 33 Hinglish and 61 English examples. UNKNOWN has 40 and 80 respectively. No tags are missing. Short phrases can be ambiguous.

The 382 person spans include 302 first names (some with professional titles) and 80 family terms. The example vocabulary was written independently of personal files and contacts. Six first names appear only in dev. Checks also scan outside slots for retired aliases and reserved names in training.

64 of 77 numeric Hinglish clock spans use baje (83.1%). Daypart-only expressions are excluded from this rate. The checker tests hour and daypart compatibility and rejects duplicate time markers. Date-first wording fell from 139 rows in the preceding pilot to 64, across 198 current Hinglish date annotations. This measures word order, not how natural a sentence sounds.

The 1,790 candidate train rows and 210 dev rows share no detected families. Dev includes 87 data.csv and 30 train_pool_clean.csv rows. The 1,286 groups link normalized and token-sorted neighbors at 87% similarity and slot-substituted sentence forms at 93%, transitively across sources. Other semantic paraphrases can escape detection. This split does not establish independence by author.

The pilot has 1,395 distinct forms after slot substitution, 41–120 per intent, with peak reuse of 30 and 761 distinct task or new_name values. It does not demonstrate 100 independent patterns for every intent. The archived compositional bank is excluded from these counts.

All rows have intent, language and slot annotations, including explicit empty lists. Imported annotations were reviewed by source reference. Synthetic annotations derive from reviewed forms. Automated checks cover required slots, span boundaries and label validity. All 2,493 spans aligned with MuRIL tokens and the longest sequence used 31 of 64 tokens. Semantic correctness still needs human review. The separate 100-row slot draft stays outside the pilot.

## Eligibility and rejection audit

| Legacy outcome | Rows |
|---|---:|
| Original rows | 2,770 |
| Held-out match before substitution | 130 |
| Held-out match after substitution | 1 |
| Duplicate after normalization | 2 |
| Empty | 0 |
| Unsupported intent | 0 |
| PII metadata flag | 0 |
| Identifier pattern | 0 |
| **Eligible** | **2,637** |

484 legacy rows went through name substitution before final screening. All 2,637 eligible legacy rows remain in the local pool, including 2,236 outside this pilot. The future scale check requires each eligible reference once across train and dev. The optional my_train.csv was absent. Name masking is specific to pinned inputs and cannot rule out indirect identifiers.

110 of 111 eligible direct public imports were used. One further PRESTO record was excluded after name replacement due to overlap. During synthetic selection the builder skipped 18 duplicates, six overlaps and 14 attempts above the reuse cap. See [provenance](data/SOURCES.md) and local/data_report.json for details.

## Verification and gates

Python 3.12.10, PyTorch 2.11.0+cu128, CUDA 12.8 and Transformers 4.57.6. The RTX 5050 Laptop GPU reports 8,123.75 MiB via CUDA and 8,151 MiB via nvidia-smi. The GPU matrix gate passed. The earlier MuRIL smoke test used inference only. All 17 tests pass. Pilot split digest is `490ef6c25f70dc5e3cb65324ac5e4b81e6f57d481ca5d7b310c0a66aa880b180`.

The shipped TF-IDF asset's full 6,726 word and 18,340 character vocabularies and IDFs matched the candidate 2,514-row training corpus to rounding tolerance. This is evidence for vectorizer inputs only. No training, dev tuning, held-out scoring, export, hosting or expansion to 50,000 rows occurred. No gate decision on model quality is possible.
