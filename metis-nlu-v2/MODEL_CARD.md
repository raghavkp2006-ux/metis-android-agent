# METIS NLU v2 · candidate design

**Status** No trained release. No claims about accuracy, safety or readiness for deployment.

The intended use is offline research on English and romanized Hindi-English personal assistant requests. This component predicts intent and character spans. It does not authorize calls, messages, edits or deletions.

The shared encoder is [google/muril-base-cased](https://huggingface.co/google/muril-base-cased/tree/afd9f36c7923d54e97903922ff1b260d091d202f). A 21-class head reads the first token. A 17-class BIO head predicts task, new_name, time, date, duration, person, message and priority. Maximum input length is 64 tokens. Longer inputs can lose important context. Invalid I transitions start a new span.

The 10,000-row review corpus includes 2,236 intent-only legacy rows and 7,764 slot-supervised rows. It preserves the approved pilot and adds 451 new normalized templates. The ai_claude examples are AI-written and test-only. The review pilot combines de-identified legacy data, direct public imports, authored whole sentences and reviewed local Qwen3 outputs with slot substitutions. See [provenance](data/SOURCES.md). No training has been authorized for this corpus. A limited list of common Indian first names and family terms can overstate person recognition even with six names reserved for dev. Templates and shared slot vocabularies can inflate dev scores. The manually reviewable slot draft is synthetic too. It cannot substitute for natural user testing. Intent-only sets cannot establish correct targets for edits. The AI-written 100-row smoke test is separate from personal examples.

The strict tier covers COMPLETE_TASK, DELETE_TASK, POSTPONE_TASK, RENAME_TASK and PRIORITIZE_TASK. Thresholds do not guarantee safety. See [REPORT.md](REPORT.md) for testing status. No weights, personal examples, credentials or checkpoints belong in this repository.
