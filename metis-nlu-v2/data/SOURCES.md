# Pilot provenance

Only training examples were eligible. The public adapters read the designated training members or fields of the original distributions. No upstream dev or test examples are sampled. Archives, extracts and row-level references remain local. The adapter checks SHA-256 before reading upstream files. The reviewed candidate cache also has a checksum.

| Source and attribution | License checked | Pilot use |
|---|---|---|
| FitzGerald et al., Amazon Science, [MASSIVE 1.0](https://github.com/alexa/massive) | [CC BY 4.0](https://huggingface.co/datasets/AmazonScience/massive/blob/main/LICENSE) | 35 US English alarm and calendar requests |
| Larson et al., CLINC, [An Evaluation Dataset for Intent Classification and Out-of-Scope Prediction](https://github.com/clinc/oos-eval) | [CC BY 3.0 Unported](https://github.com/clinc/oos-eval/blob/master/LICENSE) | 29 timer and out-of-scope requests from the train array |
| Google Research, [Hinglish-TOP](https://github.com/google-research-datasets/Hinglish-TOP-Dataset) | [Apache 2.0](https://github.com/google-research-datasets/Hinglish-TOP-Dataset/blob/main/LICENSE.md) | 27 alarm and timer requests from the human-annotated code-switched training split |
| Goel et al., Google Research, [PRESTO](https://github.com/google-research-datasets/presto#license) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | 19 single-callee English calls with complete replacement of each callee by an independently selected example name or family term and regenerated character spans |

The pilot uses independently written placeholder names, including for masked legacy records. Some imported Hinglish time expressions have normalized spacing, spelling or spoken clock wording. Character offsets were updated after substitution. All four sources were subsetted and mapped to METIS labels. Public selections are purposive samples of compatible domains. They are not representative of the entire datasets. The PRESTO adapter accepts only a complete utterance match against the annotated callee and a call construction. Attribution, applicable upstream license texts and notices must accompany any future redistribution. The linked upstream repositories retain their respective copyright notices. No external dataset is redistributed by this PR.

## GPU paraphrases

The RTX 5050 Laptop GPU ran [Qwen3-1.7B](https://huggingface.co/Qwen/Qwen3-1.7B) in non-thinking mode with [Unsloth Q4_K_M](https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/tree/d7f544eead698dbd1f15126ef60b45a1e1933222), Apache 2.0. Only authored scenarios went to the loopback server. The 265 requests covered all 21 intents. Reviewed and edited sentence forms in `qwen_review.json` include prompt attempt and line references. Each form can supply multiple pilot rows with different slot values. Repetitive and unnatural code-switching limited usable Hinglish outputs. Most synthetic Hinglish examples were written separately.

To repeat generation with [llama.cpp](https://github.com/ggml-org/llama.cpp/tree/master/tools/server) b13844, use the appropriate GPU device from `llama-server --list-devices`. This machine used the following command with the pinned file in the ignored local directory.

```powershell
.\local\instruct\bin\llama-server.exe -m local/instruct/instruct.gguf -ngl 99 --device Vulkan1 --host 127.0.0.1 --port 18655 --no-webui --parallel 12 -c 12288 --reasoning off --no-warmup
```

In a second shell run `.\.venv\Scripts\python.exe -m data.instruct` once with MORE unset and once with `$env:MORE=1`. Generation resumes existing caches. Regeneration does not replace the reviewed inventory. The pilot rebuild needs no running server. The earlier FLAN-T5 small pool remains separate, with zero rows in this pilot.

The pre-existing legacy pool has [its own provenance record](../../ml/nlu_v1/generated/SOURCES.md). Its counts are kept separate from direct public imports.
