package dev.metis.agent.presentation.navigation

import dev.metis.agent.domain.agent.AcceptPlanAction
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.GENERIC_UNSUPPORTED_MESSAGE
import dev.metis.agent.domain.agent.FieldChange
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.CallAction
import dev.metis.agent.domain.agent.CreateAlarmAction
import dev.metis.agent.domain.agent.CreatePromiseAction
import dev.metis.agent.domain.agent.CreateReminderAction
import dev.metis.agent.domain.agent.CreateTimerAction
import dev.metis.agent.domain.agent.MessageAction
import dev.metis.agent.domain.agent.REQUEST_UNSUPPORTED_MESSAGE
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.domain.agent.TimetableQueries
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Display only. A draft has no execution, confirmation or permission callback. */
internal data class ChatReply(val text: String, val drafts: List<String> = emptyList())

@Suppress("TooManyFunctions") // One display boundary, with separate handlers for each result type.
internal object ChatVoice {
    private const val TASKS = "Show my tasks"
    private const val TODAY = "Show timetable for today"
    private const val STREAK = "What's my streak?"
    private const val HELP = "What can you do?"
    private const val MINUTE = 60L
    private const val MAX_CHOICES = 3
    private const val REMINDER_EXAMPLE = "Remind me tomorrow to take a break"
    private val explore = listOf(TASKS, TODAY, HELP)
    private val overview = listOf(TODAY, TASKS, STREAK)
    private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)
    private val streaks = setOf("what's my streak", "what is my streak", "my streak", "show my streak")
    private val genericUnsupported = setOf(REQUEST_UNSUPPORTED_MESSAGE, GENERIC_UNSUPPORTED_MESSAGE)
    private val fallbackFields = setOf("intent", "read scope / person / topic / filters")

    private fun key(input: String) = ChatLanguage.key(input)

    private fun fallback(result: AgentResult) =
        result.followUp?.missingFields?.singleOrNull() in fallbackFields ||
            result.status == AgentResultStatus.UNSUPPORTED && result.message in genericUnsupported

    fun needsFacts(input: String, result: AgentResult) =
        fallback(result) && key(input).let { it == "hi" || it in streaks }

    fun reply(input: String, result: AgentResult, facts: ChatFacts? = null, turn: Int = 0): ChatReply {
        if (fallback(result)) return conversation(key(input), facts, turn)
        return when (result.status) {
            AgentResultStatus.PROPOSAL -> proposal(result)
            AgentResultStatus.FOLLOW_UP -> question(result)
            AgentResultStatus.ANSWER -> answer(result)
            AgentResultStatus.UNSUPPORTED -> ChatReply("${result.message} Try a local request instead.", explore)
            AgentResultStatus.DENIED -> denial(input, result.message)
            AgentResultStatus.FAILED -> ChatReply("${result.message} Check the result before trying again.", explore)
        }
    }

    private fun greeting(facts: ChatFacts?): ChatReply {
        val hello = facts?.name?.let { "Hi, $it." } ?: "Hi."
        val summary = when {
            facts == null -> ""
            facts.blocks == null -> " No timetable imported. You have ${count(facts.pending, "open task")}."
            else -> " You have ${count(facts.blocks, "block")} today and ${count(facts.pending, "open task")}."
        }
        return ChatReply("$hello$summary Where would you like to start?", overview)
    }

    private fun conversation(key: String, facts: ChatFacts?, turn: Int): ChatReply = when (key) {
        "hi" -> greeting(facts)
        "thanks" ->
            ChatReply("You’re welcome. What else can I help with?", listOf(TASKS, TODAY))
        "how are you", "how are you doing" ->
            ChatReply("Thanks for asking. I’m ready to help. What’s on your mind?", overview)
        "help" ->
            ChatReply("I can check your schedule, show tasks and prepare reminders. What would you like to try?",
                listOf(TASKS, TODAY, REMINDER_EXAMPLE))
        in streaks -> {
            val summary = when (facts?.streak) {
                null -> "I couldn’t check your streak. Open Progress to try again."
                0 -> "No active streak yet. Complete a task, habit or block today to start one."
                else -> "Your current streak is ${count(facts.streak, "day")}. Open Progress to see your history."
            }
            ChatReply(summary, listOf(TASKS, TODAY))
        }
        else -> clarify(key, turn)
    }

    private val unclear = listOf(
        "I’m not sure what you mean. Could you give me a little more detail?",
        "Which task or part of your day would you like help with?",
        "I need a clearer request. Pick an option below or tell me what you’d like to do.",
    )

    private fun clarify(key: String, turn: Int) = when (key) {
        "tomorrow", "today" -> ChatReply("What would you like to check for $key?",
            listOf("Show timetable for $key", TASKS, HELP))
        "do it", "that one", "it" -> ChatReply("Which request did you mean? Choose a starting point.", explore)
        else -> {
            val message = when {
                key.startsWith("play ") || key.startsWith("stream ") ->
                    "I can’t play media here. Would you like to check your tasks instead?"
                key.startsWith("open ") -> "I can’t open that app here. What else can I help with?"
                key.contains("weather") -> "I can’t check the weather offline. I can show your schedule for today."
                else -> unclear[turn % unclear.size]
            }
            ChatReply(message, explore)
        }
    }

    private fun count(n: Int, noun: String) = "$n $noun" + if (n == 1) "" else "s"

    private fun denial(input: String, message: String) = when {
        message.contains("negated request") -> {
            val reply = when {
                key(input).startsWith("don't delete ") -> "I won’t delete anything."
                key(input).startsWith("don't remind ") -> "I won’t set a reminder."
                else -> "I won’t take that action."
            }
            ChatReply("$reply You can send a different request.", listOf(TASKS, TODAY))
        }
        message.startsWith("Clarification cancelled") || message.startsWith("Task clarification cancelled") ->
            ChatReply("I’ve stopped that request. You can start another whenever you’re ready.", listOf(TASKS, TODAY))
        else -> ChatReply("$message You can start a new request.", explore)
    }

    private fun period(field: String?): ChatReply {
        val topic = when (field) {
            "postpone" -> "new deadline"
            "am_pm" -> "alarm"
            else -> "reminder"
        }
        return ChatReply("For the $topic, did you mean AM or PM?", listOf("AM", "PM"))
    }

    private fun question(result: AgentResult): ChatReply {
        val followUp = requireNotNull(result.followUp)
        val field = followUp.missingFields.singleOrNull()
        val message = result.message
        return when {
            message == "AM or PM?" -> period(field)
            message == "What time?" -> ChatReply(
                if (field == "postpone") "What time should the task be due?" else "What time should I remind you?",
                listOf("9 AM", "6 PM", "9 PM"))
            field == "alarm_time" -> ChatReply("Please send the alarm request again with a future time and AM or PM.",
                listOf("Set an alarm for tomorrow at 7 AM", "Set an alarm for tomorrow at 8 AM"))
            field == "postpone" -> ChatReply("Which day next week should the task be due?",
                listOf("Monday", "Wednesday", "Friday"))
            field == "capability" -> ChatReply(message.substringBefore(" Your requested scope") +
                " Try a simpler search.", explore)
            field == "duration" -> ChatReply("How long should the timer run? Send the full request with a duration.",
                listOf("Set a timer for 5 minutes", "Set a timer for 15 minutes"))
            "body" in followUp.missingFields || "recipient" in followUp.missingFields ->
                ChatReply("I need the recipient and message together. Try “Message [name] saying [text]”.",
                    listOf("Message ", HELP))
            "date/time" in followUp.missingFields || field == "date/time/title" ->
                ChatReply("I need the reminder text and a future time. Send both in one request.",
                    listOf(REMINDER_EXAMPLE, HELP))
            else -> details(field, message, followUp.suggestedChoices)
        }
    }

    private fun details(field: String?, message: String, choices: List<String>) = when (field) {
        "task" -> ChatReply("I need one open, nonrecurring task. Send your request with its exact title.",
            listOf(TASKS, HELP))
        "task_confirmation" -> ChatReply(message.substringBefore(" Use the exact title.") +
            " Send the full request with the exact title.", listOf(TASKS, HELP))
        "due_date" -> ChatReply("When is the promise due?", listOf("Tomorrow", "Friday", "No deadline"))
        "description" -> ChatReply("What did you promise to do? Type the commitment.")
        "project" -> ChatReply(message, choices.take(MAX_CHOICES))
        "notification_permission" -> ChatReply(
            "Reminders need notifications. Enable them in Android settings, then request the reminder again.",
            listOf("Cancel", HELP))
        "contact_permission", "reminder_contact_permission" ->
            ChatReply("May I check your contacts for a match? You can continue without them.")
        "query" -> ChatReply("Which saved memory do you want to find? Include a topic in your search.",
            listOf("Search memory for ", HELP))
        "contact_refine", "reminder_contact_refine" -> ChatReply("I found several matches. Type a fuller name.")
        "person" -> person(message, choices)
        else -> ChatReply(message, if (choices.isEmpty()) listOf(TASKS, HELP) else emptyList())
    }

    private fun person(message: String, choices: List<String>) = when {
        choices.isNotEmpty() -> ChatReply("I found more than one match. Which person did you mean?")
        message.startsWith("Specify the saved recipient") ->
            ChatReply("Whose promises should I check? Include the person’s name in your request.",
                listOf("What did I promise ", HELP))
        else -> ChatReply(message)
    }

    private fun proposal(result: AgentResult): ChatReply {
        val action = result.proposals.singleOrNull()?.action
        val change = when (action) {
            is TaskAction -> taskChange(action)
            is AcceptPlanAction -> "Save the plan for " + action.blockTitles.joinToString { "“$it”" }
            is CreateReminderAction -> "Set a reminder for “${action.title}” on " +
                dateTime.format(action.trigger.local)
            is CreateAlarmAction -> "Set ${label(action.label, "alarm")} for ${dateTime.format(action.trigger.local)}"
            is CreateTimerAction -> "Start ${label(action.label, "timer")} for ${duration(action.durationSeconds)}"
            is CreatePromiseAction -> "Save “${action.description}” as a promise to ${action.personName}"
            is CallAction -> "Open the dialer for ${action.targetLabel}"
            is MessageAction -> "Open a message draft for ${action.recipient}"
            else -> null
        }
        return if (change == null) ChatReply("${result.message}\nReview the details before accepting.")
        else ChatReply("$change? Review the details, then accept or cancel.")
    }

    private fun label(value: String, kind: String) = when {
        value.equals(kind, true) -> if (kind == "alarm") "an alarm" else "a timer"
        else -> "the “$value” $kind"
    }

    private fun duration(seconds: Long): String {
        val minutes = seconds % MINUTE == 0L
        val amount = if (minutes) seconds / MINUTE else seconds
        val unit = if (minutes) "minute" else "second"
        return "$amount $unit" + if (amount == 1L) "" else "s"
    }

    private fun taskChange(action: TaskAction): String {
        val name = action.targetTitle?.let { "“$it”" } ?: "the selected task"
        return when (val task = action.mutation) {
            is TaskMutation.Create -> "Add “${task.title}” to your tasks"
            is TaskMutation.Postpone -> "Move $name to ${dateTime.format(task.due.local)}"
            is TaskMutation.Delete -> "Permanently delete $name"
            is TaskMutation.Update -> {
                val title = (task.patch.title as? FieldChange.Set)?.value
                val priority = (task.patch.priority as? FieldChange.Set)?.value
                when {
                    title != null -> "Rename $name to “$title”"
                    priority != null -> "Set the priority of $name to $priority"
                    else -> "Update $name"
                }
            }
            is TaskMutation.Complete -> "Mark $name complete"
        }
    }

    // Only shorten a fully recognized open-task list. Keep bounded results and dated rows intact.
    private val openTask = Regex(
        """• OPEN: (.+); due date: unavailable; completion date: unavailable; record [a-f0-9-]{36}""")
    private fun taskList(message: String): String? {
        val rows = message.lines()
        val titles = rows.drop(1).mapNotNull { openTask.matchEntire(it)?.groupValues?.get(1) }
        if (rows.first() != "Matching saved tasks (OPEN):" || titles.isEmpty() || titles.size != rows.size - 1) {
            return null
        }
        return "I found ${count(titles.size, "open task")}.\n" + titles.joinToString("\n") { "• $it" }
    }

    private fun answer(result: AgentResult): ChatReply {
        val message = result.message
        return when {
            result.completedActions.isNotEmpty() -> ChatReply("$message Review the receipt below.")
            message == "Contacts permission is needed to find this contact." ->
                ChatReply("I need access to contacts to find that person. Check the app’s permissions and try again.",
                    listOf(TASKS, HELP))
            message == TimetableQueries.NO_SCHEDULE_MSG ->
                ChatReply("I don’t have a timetable yet. Import one in Timetable to see your schedule.",
                    listOf(TASKS, HELP))
            message == "Contact proposal closed." -> ChatReply("That contact proposal is closed. Start a new request.")
            else -> {
                val tasks = taskList(message)
                when {
                    tasks != null -> ChatReply("$tasks\nTo update one, include its title in your request.",
                        listOf(TODAY, STREAK))
                    message.lineSequence().first().endsWith(" schedule:") ->
                        ChatReply("$message\nWould you like to check today’s remaining blocks?",
                            listOf("What's left today?", TASKS))
                    else -> ChatReply("$message\nWhat would you like to check next?", overview)
                }
            }
        }
    }
}
