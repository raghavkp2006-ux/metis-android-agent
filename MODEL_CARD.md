# METIS NLU v1 model card

METIS ships a 21-class TF-IDF intent classifier, including an UNKNOWN class. It runs locally in Kotlin. The [bundled JSON](app/src/main/assets/nlu_intent_model.json) has SHA-256 `46259fa5c95933f0afcceceb9d43f9d1fab200de0a1815f572ec9720a0158866`.

## Where the classifier runs

[EnglishRules](app/src/main/java/dev/metis/agent/domain/agent/EnglishRules.kt) tries structured parsing first. A recognized intent or a negated request ends that path. For unresolved input, [NluIntentClassifier](app/src/main/java/dev/metis/agent/ml/NluIntentClassifier.kt) combines word unigrams and bigrams with character sequences of length 2–5. It scores the classes and applies an intent-specific acceptance threshold. The app applies additional guards and extracts entities separately. A predicted intent alone cannot establish the right person, task or time.

## Measured intent results

The previous frozen comparison scored the asset with its shipped thresholds, before Android rules, entity extraction or confirmations. Macro-F1 averages the labels present in each file's gold answers. Each row below is a separate evaluation.

| Evaluation | Rows | Accuracy | Macro-F1 | Wrong actions | Wrong writes | Destructive errors |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| [METIS v1](metis_test_v1.csv) | 230 | 67.83% | 0.7181 | 23 | 9 | 1 |
| AI-written 100-row set | 100 | 73.00% | 0.8222 | 11 | 7 | 0 |

A wrong action is an incorrect prediction other than UNKNOWN. Wrong writes exclude read intents. Destructive errors count incorrect predictions of complete, delete, postpone, rename or prioritize. These counts overlap and describe predictions. They do not count executed operations.

On METIS v1 the classifier predicted an action on **8 of 11 negations** and **2 of 16 vague inputs**. The AI-written set had no examples in either safety slice. AI-written tests are weak evidence for real use. Neither evaluation measured end-to-end phone accuracy, slot F1 or wrong targets under a correct intent.

## Provenance and limitations

The vocabulary and IDF values matched a reconstruction from 2,514 candidate training inputs from the cleaned pool and selected v1 data rows. That check cannot establish the complete training history. The comparison excluded the legacy test split from headline results because screening found a near match to a candidate training input at the 87% similarity cutoff.

The MuRIL experiment **failed the safety gate**. On METIS v1 it made three destructive errors against a requirement of zero. It is not shipped. The [retired Phase 15 experiments](archive/legacy_ml/README.md) are separate from the current classifier.
