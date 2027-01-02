# Security

This repository is a development-stage Android scaffold. It is not ready for production personal-data storage or autonomous actions.

## Reporting a vulnerability

Use the repository's GitHub **Security -> Report a vulnerability** feature when private vulnerability reporting is enabled. If it is unavailable, open an issue requesting a private reporting channel without posting exploit details, personal content, credentials, or keys. No response-time guarantee is currently established.

## Reminder recovery

Boot recovery and notification workers require a scheduled reminder matching the original verified receipt and revision. Undo and Delete persist a cancellation record. A late worker checks it again before posting. Privacy deletion removes the reminder and redacts personal history.

Delete to Trash stores the 30-day deadline in the encrypted cancellation record. Restore as cancelled appends a separate local receipt and audit entry. The original cancellation stays intact. A new request is required to schedule again. Expired entries are ineligible for restore and are purged during reminder reconciliation or boot recovery. This uses the existing Room v12 schema.

## Current controls

No internet permission, remote endpoint, account credentials or release signing key is included. Runtime permissions cover notifications, microphone input and optional contact lookup. Denial leaves unrelated features usable. WorkManager contributes normal wake-lock, boot, network-state and foreground-service declarations. Backup/transfer and cleartext traffic remain disabled. Schema v12 stores local records in app-private Room with Keystore-encrypted personal fields and authenticated row/column bindings. Linked-content deletion redacts history and preserves deduplication tombstones. Key loss and encryption failures fail closed; no destructive schema fallback or personal-content logging is installed. Debug seeding/inspection and Compose tooling remain excluded from release.

Unit tests check source privacy configuration. Instrumented tests check packaged permissions and application flags, plus launch/recreation. Lint and Detekt are required verification steps; no lint baseline or blanket suppression is used to hide issues. Gradle wrapper download integrity is pinned by its distribution checksum.

## Required before later features

Typed actions and current policy/permission checks; bound expiring confirmation; safe entity/date resolution; idempotent dispatch/reconciliation; verified receipts/events/audit; encrypted sensitive fields; no personal logs; tested database migrations; explicit deletion and recovery controls. Treat all observed or retrieved content as untrusted data. User autonomy settings cannot authorize R3 actions automatically.

## Chat execution and recovery

Sending a clear command authorizes the requested action within the current policy.
Answer-only mode blocks writes. Each action still consumes its own canonical expiring
proposal once and rechecks permissions, policy, revisions and dependencies at execution.
The stored confirmation ID correlates this check with the audit. It does not imply a second tap.
Results come from receipts. A failed check must never be displayed as success.

Negation stops the whole command before splitting or answering pending questions.
Unclear people, times and tasks require clarification. A fresh request is required for
[disallowed model predictions](MODEL_CARD.md), including all five task mutations.
Each clear part of a two-part request runs separately. One denial leaves the other receipt intact.

Task deletion remains R3. Only one exact, open, nonrecurring, unlinked task is eligible.
Room v11 moves its encrypted fields into task_trash in the deletion transaction and scrubs
personal history. Room v12 retains generated plan blocks with the task and checks for scheduling conflicts on restore. Undo or Restore from Trash in Task actions rechecks policy, identity,
expiry and collisions, then restores the original ID with a newer revision. At 30 elapsed
days restoration fails, including from a stale receipt. Expired rows are purged on database
open and during trash operations. Older permanent deletions have no recoverable snapshot.

Undo checks revisions for local edits, promises and all blocks of a plan. A promise-created
person is removed only when unchanged and unshared. Reminder Undo cancels registration.
Delivery has a separate policy and permission check, and past notifications cannot be recalled.
Android controls Clock, dialer and message composer handoffs. METIS has no guaranteed inverse
for these launches and never uses an ML prediction to launch them.

Pin dependency versions in the version catalog, review dependency updates, and never commit tokens, keystores, local.properties, personal seed data, or SDK/build output. Production signing, supply-chain review, security/performance/battery testing, and real-device compatibility are Phase 17–19 gates.
