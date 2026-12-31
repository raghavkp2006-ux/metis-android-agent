# METIS NLU v2 · 10,000-row data report

**Data checks passed. Training remains disabled.** The new corpus is in the ignored local/scale10k directory. It retains every approved pilot utterance and all 2,637 eligible legacy references exactly once. The splits were regrouped across the entire corpus. No held-out examples were used to generate sentences or tune a model.

## Corpus composition

| Source | Train | Dev | Total |
|---|---:|---:|---:|
| data.csv | 480 | 129 | 609 |
| train_pool_clean.csv | 1,931 | 97 | 2,028 |
| New authored forms | 2,676 | 318 | 2,994 |
| Pilot authored forms | 2,264 | 159 | 2,423 |
| Reviewed Qwen3 forms | 1,575 | 261 | 1,836 |
| MASSIVE | 31 | 4 | 35 |
| CLINC150 | 20 | 9 | 29 |
| Hinglish-TOP | 23 | 4 | 27 |
| PRESTO | 0 | 19 | 19 |
| **Total** | **9,000** | **1,000** | **10,000** |

All 21 intents occur in both languages in both splits. UNKNOWN has 540 train and 60 dev examples. Each other intent has 423 train and 47 dev examples. Train includes 3,143 Romanised Hinglish and 5,857 English rows. Dev includes 357 Romanised Hinglish and 643 English rows. Source proportions reflect the decision to keep related utterances together. The first grouping attempt missed language coverage in dev and was rejected. The final assignment reserves entire components by language before filling the per-intent totals.

## Shape and leakage checks

- 451 new normalized sentence templates were used across all intents, with 18 to 39 per intent. These yielded 2,994 rows. Qwen3 rows reuse previously reviewed forms. No new model inference was needed for paraphrasing.
- The same shape rules found 1,362 forms in the pilot and 4,075 in the full corpus. The 2,713 additional forms include imported rows. The maximum was 30 across both splits combined under each of three counts covering annotated skeletons, normalized text shapes and source templates. There were 1,233 distinct task or replacement title values.
- Shape checks replace spans with types and mask names, topics and common values. Template checks operate before substitution. Open-ended unannotated legacy text relies on lexical heuristics, so the counts cannot establish semantic uniqueness.
- The checker found zero duplicate normalized texts, zero shared shapes or families, zero train/dev near matches and zero held-out matches. There are 3,845 connected groups. Both ordinary and token-sorted text use an 87% similarity cutoff. Normalized shape similarity uses 93%. All six reserved names appear in dev and none occur in train, including outside person slots.
- The checker screened test.csv (128), raghav_test_100.csv (100, AI-written), device_test_60.csv (60), metis_test_v1.csv (230), my_phrases.csv (40) and the separate 100-row slot draft. **All 40 rows marked ai_claude in my_phrases.csv were written by AI.** They remain test-only and supply no evidence about authentic typed inputs. Only the checker read the file. The report uses aggregate counts.
- Of 2,770 legacy inputs, 130 matched before name replacement, one matched after replacement and two were duplicates. The other rejection categories were zero. The builder revised clock phrasing or title/name combinations on 83 additional legacy records. It checked the resulting texts again. Generation rejected 940 duplicates and 39 overlaps. The optional my_train.csv was absent.

## Annotation and verification limits

7,764 rows have explicit slot supervision, including empty lists for utterances without executable slots. All 9,305 spans aligned to MuRIL token boundaries. The longest input used 44 of 64 tokens. Of the 325 annotated numeric Hinglish clock times, 312 used baje. Of 664 Hinglish date annotations, 149 started a sentence.

The remaining 2,236 legacy records (2,143 train and 93 dev) have intent labels only. Their null slots are masked from slot loss. The inherited data includes 168 examples tagged as multi-intent. Some retain a single action label despite containing several requests. These labels and implicit slot boundaries merit review before training. Structural checks do not establish semantic correctness.

All 21 tests passed. The split digest including the independent slot draft is `8eb66defae294e8ac989c154718970f24973852c565a1877df8918f2bb71c559`. No training, calibration, evaluation scoring, exporting or hosting took place.

## Approved 2,000-row pilot history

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

484 legacy rows went through name substitution before final screening. All 2,637 eligible legacy rows remain in the local pool, including 2,236 outside this pilot. The scale check requires each eligible reference once across train and dev. The optional my_train.csv was absent. Name masking is specific to pinned inputs and cannot rule out indirect identifiers.

110 of 111 eligible direct public imports were used. One further PRESTO record was excluded after name replacement due to overlap. During synthetic selection the builder skipped 18 duplicates, six overlaps and 14 attempts above the reuse cap. See [provenance](data/SOURCES.md) and local/data_report.json for details.

## Pilot environment and model gates

Python 3.12.10, PyTorch 2.11.0+cu128, CUDA 12.8 and Transformers 4.57.6. The RTX 5050 Laptop GPU reports 8,123.75 MiB via CUDA and 8,151 MiB via nvidia-smi. The GPU matrix gate passed. The earlier MuRIL smoke test used inference only. The pilot passed 17 tests. Pilot split digest is `490ef6c25f70dc5e3cb65324ac5e4b81e6f57d481ca5d7b310c0a66aa880b180`.

The shipped TF-IDF asset's full 6,726 word and 18,340 character vocabularies and IDFs matched the candidate 2,514-row training corpus to rounding tolerance. This is evidence for vectorizer inputs only. No training, dev tuning, held-out scoring, export, hosting or expansion to 50,000 rows occurred. No gate decision on model quality is possible.
