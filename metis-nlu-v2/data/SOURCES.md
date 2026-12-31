# Pilot provenance

Only training examples were eligible. The public adapters read the designated training members or fields of the original distributions. No upstream dev or test examples are sampled. Archives, extracts and row-level references remain local. The adapter checks SHA-256 before reading upstream files. The reviewed candidate cache also has a checksum.

| Source and attribution | License checked | Pilot use |
|---|---|---|
| FitzGerald et al., Amazon Science, [MASSIVE 1.0](https://github.com/alexa/massive) | [CC BY 4.0](https://huggingface.co/datasets/AmazonScience/massive/blob/main/LICENSE) | 35 US English alarm and calendar requests |
| Larson et al., CLINC, [An Evaluation Dataset for Intent Classification and Out-of-Scope Prediction](https://github.com/clinc/oos-eval) | [CC BY 3.0 Unported](https://github.com/clinc/oos-eval/blob/master/LICENSE) | 29 timer and out-of-scope requests from the train array |
| Google Research, [Hinglish-TOP](https://github.com/google-research-datasets/Hinglish-TOP-Dataset) | [Apache 2.0](https://github.com/google-research-datasets/Hinglish-TOP-Dataset/blob/main/LICENSE.md) | 28 alarm and timer requests from the human-annotated code-switched training split |
| Goel et al., Google Research, [PRESTO](https://github.com/google-research-datasets/presto#license) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | 20 single-callee English calls with complete replacement of each callee by a fictional alias and regenerated character spans |

All four sources were subsetted and mapped to METIS labels. Public selections are purposive samples of compatible domains. They are not representative of the entire datasets. The PRESTO adapter accepts only a complete utterance match against the annotated callee and a call construction. Attribution, applicable upstream license texts and notices must accompany any future redistribution. The linked upstream repositories retain their respective copyright notices. No external dataset is redistributed by this PR.

## GPU paraphrases

[Google FLAN-T5 small](https://huggingface.co/google/flan-t5-small), Apache 2.0, revision `0fc9ddf78a1e988dac52e2dac162b0ede4fd74ab`, ran locally on the RTX 5050 Laptop GPU. Only authored prompts were provided. The local generator emitted 417 candidates after basic length and copy filters. The pilot includes 16 reviewed rewrites, indexed with their original prompts in `gpu_review.json`. The remaining 401 were not selected. Some outputs answered the prompt or changed its meaning. No candidates are automatically accepted on regeneration.

To repeat inference, place the pinned model's safetensors, tokenizer JSON, special token map and configuration files under ignored `local/flan/` and run `.\.venv\Scripts\python.exe -m data.paraphrase`. The optional NER audit used [dslim/bert-base-NER](https://huggingface.co/dslim/bert-base-NER) at revision `d1a3e8f13f8c3566299d95fcfc9a8d2382a9affc`. The build uses reviewed token positions, so neither model is needed to rebuild the pilot.

The pre-existing legacy pool has [its own provenance record](../../ml/nlu_v1/generated/SOURCES.md). Its counts are kept separate from direct public imports.
