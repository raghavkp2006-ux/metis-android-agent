# Chat before the response layer

Baseline a8d6243. The [source inventory](reply-inventory.tsv) indexes message templates and fragments by file and line relative to app/src/main/java/dev/metis/agent. Android resource paths start at app/src/main. It includes the six result types, generated read answers, validation, receipts, proposal details, controls and shared constants. This is a conservative static list. Adjacent diagnostic strings, field names and parser examples appear too. Interpolation, joins, saved titles, contact choices and platform errors can produce unlimited values at runtime. The index records source fragments rather than personal values.

## Where a conversation can stop

| Path | Baseline behavior | Missing next step |
| --- | --- | --- |
| Greeting and courtesy | Only the empty screen greets. Typed greetings, thanks and help go through task and read routing. | Acknowledgement and useful local choices |
| Unknown intent or low confidence | Generic clarification repeats the input. | Concrete examples |
| Unsupported command | Command understanding unavailable, even for known unsupported actions. | Supported alternatives |
| Read scope, resource or filter outside grammar | Long safety explanation repeats the whole request. | A narrower supported read |
| Missing task, person, duration, date, title, priority, project or message | Free text only for most fields. Some prompts need a full restatement. | Show how to answer or restate |
| Missing time or period | Bare questions with no subject or tappable answers. | Keep the subject and offer time choices |
| Ambiguous references and contacts | Some choice lists work. Other suggested choices have no button renderer. | Preserve bound choices and permission controls |
| Timetable, saved records, planner and progress | Empty, unavailable and populated answers often end with raw data. | Relevant follow-on query without assuming availability |
| Proposal | Generic review text. The card contains the actual action and required confirmation. | Name the proposed change and retain the card |
| Denial, cancellation or expired question | Technical denial or an inactive card. | Respect a refusal, explain how to start again |
| Failure, uncertain outcome, receipt or undo | Raw reason, sometimes the only evidence of whether an effect occurred. | Preserve outcome and verification, avoid a blind retry |
| Multiple requests, dismissed cards and history | A previous question can block a later choice. Historical cards cannot act. | Limit buttons to the current eligible question and keep older replies inert |

The rendering boundary is ChatWorkspace, including primary results, parts and outcomes. RequestViewModel owns pending state. TaskRequestActions owns the original confirmation and undo controls. The baseline table describes conversation paths, not counts of user incidents.

## After the change

[20 before-and-after conversations](comparison.md) · [230 routing comparisons](routing.csv) · [Phone test instructions](../../tools/phone_progress/README.md)

ChatVoice formats the response after the agent has returned. The original result and proposal objects still drive the cards. The new suggestion chips fill editable drafts. Contact selection and permission controls retain their existing paths. A short greeting or a streak question can read a local snapshot from the active profile, open tasks and the Progress calculation. If that read fails or times out, the reply omits unavailable counts or explains that the streak is unavailable. The snapshot belongs to that conversation turn.

The paired phone test checked all 26 turns in 20 conversations. The separate corpus test found identical statuses, proposal types and follow-up fields in 230 rows. Each build proposed 52 actions. All eight negations and seven vague requests had zero proposals. This comparison covers routing, not the full contents of every action or acceptance.
