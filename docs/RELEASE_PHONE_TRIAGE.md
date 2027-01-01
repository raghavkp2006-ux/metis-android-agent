# Release phone test triage

## Comparison before changes

Both builds ran the same five methods in the same order on one Android 14 Google APIs x86_64 emulator (API 34, UE1A.230829.050/12077443). The completed runs matched the original CPH2691 failures. All five are stale UI expectations. The release change to reminder negation is independent of these failures.

| Test | Base 467a239 | Release 43abc5d | Exact text sought by the failed assertion | Cause | Updated emulator |
| --- | --- | --- | --- | --- | --- |
| ActionContactPermissionScreenTest.rationaleIsVisibleBeforePermissionCallbackAndSkipDoesNotPrompt | Fail | Fail | Allow Contacts access to check this name? You can continue without access. | The fixture supplied the internal question. Chat presents its own contact permission rationale. | Pass |
| PlannerScreenTest.realComposerAcceptsConflictFreePlanThenSeparatelyReviewsAcceptsAndCancelsReminder | Fail | Fail | Reminder registration cancelled and verified. | After cancelling the plan's reminder, the reply includes a next-step question. | Pass |
| ReminderScreenTest.proposalDisclosesPrecisionAndOnlyAcceptedReminderCanBeCancelled | Fail | Fail | Reminder registration cancelled and verified. | Direct reminder cancellation uses the same follow-up question. | Pass |
| TaskActionScreenTest.reviewingCancellingAcceptingAndUndoingUseOneVisibleTaskFlow | Fail | Fail | Task saved and verified on this device. | The accepted task has a receipt and the reply points to it. | Pass |
| TaskActionScreenTest.taskCompletionShowsExactTitleAndChangesStatusOnlyAfterAcceptance | Fail | Fail | Task completion verified on this device. | The completion receipt adds the same guidance. | Pass |

The first assertion reported `Failed: assertExists. Reason: Expected exactly '1' node but could not find any node that satisfies: (Text + InputText + EditableText contains '<text>' (ignoreCase: false))`. The others reported `No node found that matches Text + InputText + EditableText contains '<text>' (ignoreCase: false) in scrollable container`. The table supplies each value of `<text>`. Compose uses exact text matching here despite the diagnostic saying “contains”.

In the first emulator attempt, the base task-completion test timed out waiting for a request proposal and the emulator disconnected during the release run. Both builds were run again on the same AVD with host graphics. The two complete runs above reproduced the phone assertions. The earlier timeout did not recur.

## Why the assertions changed

[ChatWorkspace](../app/src/main/java/dev/metis/agent/presentation/navigation/ChatWorkspace.kt) displays the reply from [ChatVoice](../app/src/main/java/dev/metis/agent/presentation/navigation/ChatVoice.kt). The existing presentation rules explicitly ask “May I check your contacts for a match? You can continue without them.” They append “Review the receipt below.” for completed actions and “What would you like to check next?” on a new line after ordinary undo answers.

The tests now check the complete displayed replies. They still verify the underlying action messages, permission callbacks, state transitions and undo behavior. The same correction applies to task undo steps that the old assertions prevented from running. No production code changed during triage.

## Conversation check

On the original phone run, case 0, turn 1 returned FOLLOW_UP with “Notification permission is needed to do this. Allow?” after the PM answer. The transcript checker expected a 16:00 reminder proposal. The conversation probe ran before the planner test requested notification permission for the isolated app. Its original retry passed after permission was granted. The probe now calls the existing isolated notification helper before seeding its fixtures so it can run independently.

## Full physical phone rerun

The CPH2691 (API 37) ran the isolated release-check app with the phone probes and both reminder regression cases. Both installed package signatures matched before the in-place update. No uninstall or data clear was used.

- 275 passed, including all five cases above. Zero failed.
- Three explicitly ignored host-only checks cover disabled notifications and two stages of restart verification.
- The transcript checker passed 95 turns, including 24 exact proposals and 21 controls without proposals.
- Notification permission was already granted during the full rerun. The new helper's first-grant path was not retested with a fresh phone installation.
