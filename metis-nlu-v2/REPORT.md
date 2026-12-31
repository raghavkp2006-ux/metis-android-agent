# METIS NLU v2 · 2,000-row pilot

**Review pending. Training disabled.** The configured personal file did not exist at build time. Four repository held-out files and the regenerated slot draft were screened by the checker. No normalized or near match survived in either split under the documented rule. This is not a completed five-set leakage check.

## Pilot composition

| Source | Rows |
|---|---:|
| Legacy data.csv | 215 |
| Legacy train_pool_clean.csv | 767 |
| Authored compositional patterns | 890 |
| MASSIVE | 35 |
| CLINC150 | 29 |
| Hinglish-TOP | 28 |
| PRESTO | 20 |
| Locally generated FLAN-T5 paraphrases | 16 |
| **Total** | **2,000** |

All 2,000 normalized texts are unique. Each non-UNKNOWN intent has 94 rows. UNKNOWN has 120. There are 944 English, 352 Hinglish and 704 language-unmarked rows. Tags are heuristic. Each intent has ten dev rows, for 210 synthetic dev examples and 1,790 candidate training examples. Dev uses isolated pattern families. The synthetic-only dev distribution is a limitation.

The inventory contains 100 distinct clause combinations per intent before value substitution and style noise, plus legacy templates. These are compositional combinations of ten heads with ten complements, not 100 independently written paraphrases. The pilot cannot exhibit all 2,100 inventory entries. It contains 1,977 distinct pattern keys across all sources, with 78–120 per intent and peak reuse of 10. Imported keys normalize aliases, common numbers and politeness markers but can miss related forms. The title bank has 546 entries. There are 562 distinct task or new_name values observed, including renamed variants.

Of the 2,000 rows, 910 have slot supervision with 1,298 spans. The 1,090 intent-only examples are masked for slot loss. MuRIL tokenization preserved all annotated boundaries and no pilot input exceeded 64 tokens. The regenerated 100-row slot draft has five examples per non-UNKNOWN intent, 60 Hinglish and 40 English. It awaits human review.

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

491 eligible rows had personal-name tokens replaced. This count excludes two technical uses of “dev set” caught in a follow-up review. Eligible contact-bearing categories include 92 calls, 71 messages, 126 promises and 124 commitment queries. A total of 982 eligible legacy rows were sampled. The remaining 1,656 were retained locally outside the pilot. Name masking is specific to the pinned files and cannot guarantee that every indirect identifier was recognized.

The public adapters considered 80 candidates per source and selected 35, 29, 28 and 20 respectively after domain and quality review. All 112 selected examples survived the checker. Of 417 local model candidates, 16 were selected. Six synthetic generation attempts were skipped for overlap. See [provenance](data/SOURCES.md) and the ignored local data report for per-source counts.

## Verification and gates

Python 3.12.10, PyTorch 2.11.0+cu128, CUDA 12.8 and Transformers 4.57.6. The RTX 5050 Laptop GPU reports 8,123.75 MiB via CUDA and 8,151 MiB via nvidia-smi. The GPU matrix gate passed. The earlier MuRIL smoke test used inference only. Twelve tests pass. Pilot split digest is `7c267baa1b50be1f0a2c29ae2d6b7182b9193b347bb6e5f5ff819faf8736eff0`.

The shipped TF-IDF asset's full 6,726 word and 18,340 character vocabularies and IDFs matched the candidate 2,514-row training corpus to rounding tolerance. This is evidence for vectorizer inputs only. No training, dev tuning, held-out scoring, export, hosting or expansion to 50,000 rows occurred. No gate decision on model quality is possible.
