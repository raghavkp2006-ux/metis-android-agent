package dev.metis.agent

import dev.metis.agent.domain.contacts.ContactCandidate
import dev.metis.agent.domain.contacts.ContactMatcher
import dev.metis.agent.domain.contacts.ContactsResolver
import dev.metis.agent.domain.storage.SavedPerson
import dev.metis.agent.domain.storage.SavedTask
import dev.metis.agent.platform.ContactsPermissionPolicy
import dev.metis.agent.presentation.navigation.requestModelFor
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.semantics.SemanticsProperties
import dev.metis.agent.domain.storage.SavedUserProfile
import dev.metis.agent.domain.storage.ScheduleBlock
import dev.metis.agent.domain.storage.ScheduleKind
import dev.metis.agent.data.storage.BlockCheckin
import java.time.LocalDate
import org.json.JSONObject
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.ml.NluIntentClassifier
import dev.metis.agent.presentation.navigation.RequestViewModel
import dev.metis.agent.presentation.navigation.ShellDestination
import org.json.JSONArray
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PhoneProbeTest {
    @get:Rule(order = 0) val isolated = IsolatedAppStateRule()
    @get:Rule(order = 1) val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var vm: RequestViewModel
    @Before fun prepare() {
        ui.enterFrontend()
        vm = ui.runOnIdle { ViewModelProvider(ui.activity)[RequestViewModel::class.java] }
    }

    private val contacts = listOf("Arjun", "Priya", "Sam", "lab assistant", "brother", "bhaiya",
        "warden", "project partner", "mentor", "sir", "team").mapIndexed { i, name ->
        ContactCandidate("synthetic-$i", name, lookupKey = "probe-$i", phoneNumber = "+120255501${10 + i}")
    }
    private val resolver = object : ContactsResolver {
        override suspend fun resolve(query: String) = ContactMatcher.resolve(query, contacts)
        override suspend fun resolvePerson(query: String) = ContactMatcher.resolvePerson(query, contacts)
    }

    private val names = mutableMapOf<String, String>()

    private fun seed() = runBlocking {
        val repository = PersonalStorage.repository(ui.activity)
        listOf("lab report", "DSP assignment", "reading", "resume update", "gym", "quiz prep", "poster work",
            "laundry", "buy breadboard", "viva prep", "clean desk", "train ticket", "old quiz", "assignment",
            "resume", "poster", "quiz", "viva", "dentist", "book train tickets").forEach {
            val task = SavedTask(it, estimatedSeconds = 900)
            names[task.metadata.id.toString()] = it
            repository.saveTask(task)
        }
        contacts.forEach {
            val person = SavedPerson(it.displayName, phone = it.phoneNumber,
                contactLookupKey = it.lookupKey)
            names[person.metadata.id.toString()] = it.displayName
            repository.foundation.person.save(person)
        }
    }

    private fun send(text: String): String {
        var start = 0L
        var returned = 0L
        ui.runOnUiThread {
            vm.dismiss()
            start = System.nanoTime()
            vm.submit(text, ShellDestination.AGENT)
            returned = System.nanoTime()
        }
        val state = runBlocking { withTimeout(30000) {
            vm.uiState.first { !it.busy && it.turns.isNotEmpty() && it.result != null }
        } }
        val end = System.nanoTime()
        val results = listOfNotNull(state.result) + state.parts
        check(results.all { it.completedActions.isEmpty() })
        val actions = results.flatMap { it.proposals }.joinToString("|") {
            val a = it.action
            if (a is TaskAction) when(val m = a.mutation) {
                is TaskMutation.Update -> if (m.patch.priority is dev.metis.agent.domain.agent.FieldChange.Set)
                    "PRIORITIZE_TASK" else "RENAME_TASK"
                else -> m.javaClass.simpleName.uppercase() + "_TASK"
            } else a.type.name
        }
        val fields = results.flatMap { it.followUp?.missingFields.orEmpty() }.sorted().joinToString("|")
        return "${(returned-start)/1e6},${(end-start)/1e6},${state.result?.status},$actions,$fields"
    }

    @Test fun typingFrames() {
        check(android.os.Build.VERSION.SDK_INT >= 31)
        val samples = CopyOnWriteArrayList<String>()
        val window = ui.activity.window
        val listener = Window.OnFrameMetricsAvailableListener { _, frame, dropped ->
            val total = frame.getMetric(FrameMetrics.TOTAL_DURATION)
            val budget = frame.getMetric(FrameMetrics.DEADLINE)
            samples.add("$total,$budget,$dropped")
        }
        val input = ui.onNodeWithTag("composer_input")
        input.performTextInput("Warm up")
        input.performTextClearance()
        ui.runOnIdle { window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper())) }
        repeat(3) {
            for (c in "What should I do today?") input.performTextInput(c.toString())
            input.performTextClearance()
        }
        ui.runOnIdle { window.removeOnFrameMetricsAvailableListener(listener) }
        check(samples.isNotEmpty())
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putString("frame_samples", samples.joinToString(";"))
        })
    }

    @Test fun timing() {
        val output = File(ui.activity.filesDir, "timing.txt")
        val frames = CopyOnWriteArrayList<Long>()
        val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            frames.add(m.getMetric(FrameMetrics.TOTAL_DURATION))
        }
        val window = ui.activity.window
        ui.runOnIdle { window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper())) }
        val input = ui.onNodeWithTag("composer_input")
        val phrase = "What should I do today?"
        repeat(3) {
            for (c in phrase) input.performTextInput(c.toString())
            input.performTextClearance()
        }
        ui.runOnIdle { window.removeOnFrameMetricsAvailableListener(listener) }
        output.writeText("frames=" + frames.joinToString(",") + "\n")
        repeat(12) {
            output.appendText(send(if (it % 2 == 0) phrase else "add task review meeting notes") + "\n")
            ui.waitForIdle()
        }
    }

    @Test fun proposalsOnly() {
        seed()
        val context = ui.activity.applicationContext
        val source = InstrumentationRegistry.getInstrumentation().context.assets
        val rows = JSONArray(source.open("phrases.json").bufferedReader().use { it.readText() })
        check(rows.length() == 230 && NluIntentClassifier.ML_FALLBACK_ENABLED)
        val output = File(ui.activity.filesDir, "proposals.csv")
        output.writeText("index,submit_ms,result_ms,status,proposals,fields\n")
        for (i in 0 until rows.length()) {
            // One independent production agent chain per request, including its working memory.
            vm = ui.runOnIdle { requestModelFor(context, ContactsPermissionPolicy(context), resolver) }
            output.appendText("${i+1}," + send(rows.getString(i)) + "\n")
        }
        check(NluIntentClassifier.getOrCreate { null } != null) { "ML asset never loaded" }
    }

    @Test fun conversations() {
        // The scripts expect reminder proposals even when this probe runs before notification tests.
        requireTestNotifications(ui.activity)
        seed()
        val context = ui.activity.applicationContext
        val source = InstrumentationRegistry.getInstrumentation().context.assets
        val cases = JSONArray(source.open("conversations.json").bufferedReader().use { it.readText() })
        val output = File(ui.activity.filesDir, "turns.tsv")
        output.writeText("case\tinput\tstatus\tmessage\tactions\n")
        // Keep the checker's device date, but run before all same-day fixture deadlines.
        val zone = java.time.ZoneId.systemDefault()
        val morning = LocalDate.now(zone).atTime(10, 0).atZone(zone)
        val clock = java.time.Clock.fixed(morning.toInstant(), zone)
        for (i in 0 until cases.length()) {
            vm = ui.runOnIdle { requestModelFor(context, ContactsPermissionPolicy(context), resolver, clock) }
            val script = cases.getJSONArray(i)
            for (turn in 1..script.length()) {
                val input = script.getString(turn - 1)
                ui.runOnUiThread { check(vm.submit(input, ShellDestination.AGENT)) }
                val state = runBlocking { withTimeout(30000) {
                    vm.uiState.first { !it.busy && it.turns.size == turn && it.result != null }
                } }
                val result = requireNotNull(state.result)
                val results = state.parts + result
                check(results.all { it.completedActions.isEmpty() })
                val actions = results.flatMap { it.proposals }.joinToString("|") {
                    val a = it.action
                    val m = (a as? TaskAction)?.mutation
                    when {
                        m is TaskMutation.Postpone ->
                            "postpone ${names[m.target.reference.id.toString()]} ${m.due.local}"
                        a is dev.metis.agent.domain.agent.CreateReminderAction -> {
                            check(a.taskId == null)
                            val person = a.personId?.let { id -> names.getValue(id.toString()) }
                            "remind ${a.title} ${a.trigger.local} ${a.personName} $person"
                        }
                        else -> a.type.name
                    }
                }
                val message = result.message.replace('\n', ' ').replace('\t', ' ')
                output.appendText("$i\t$input\t${result.status}\t$message\t$actions\n")
            }
        }
    }

    @Test fun chatVariations() {
        val repo = PersonalStorage.repository(ui.activity)
        fun submit(input: String, expected: String, create: Boolean = false) {
            ui.runOnIdle { vm.dismiss() }
            ui.waitForIdle()
            ui.runOnIdle { check(vm.submit(input, ShellDestination.AGENT)) }
            val state = runBlocking { withTimeout(30000) {
                vm.uiState.first { !it.busy && it.turns.size == 1 && it.result != null }
            } }
            val result = requireNotNull(state.result)
            check(result.completedActions.isEmpty() && state.parts.isEmpty())
            check(state.turns.single().text == input)
            if (create) {
                val proposal = result.proposals.single()
                check(proposal.requiresConfirmation)
                check(((proposal.action as TaskAction).mutation as TaskMutation.Create).title == "buy pens")
            } else check(result.proposals.isEmpty()) { input }
            ui.waitForIdle()
            val messages = ui.onAllNodes(hasAnyAncestor(hasTestTag("request_result")), useUnmergedTree = true)
                .fetchSemanticsNodes().flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() } }
            check(messages.any { it.text.contains(expected) }) { "$input -> $messages" }
        }
        submit("hi", "No timetable imported")
        runBlocking {
            repo.saveTask(SavedTask("lab report"))
            repo.timetable.replaceSchedule(List(13) {
                ScheduleBlock("block-$it", LocalDate.now().dayOfWeek.value, 420 + it * 60, 465 + it * 60,
                    "Study $it", ScheduleKind.ROUTINE, true)
            }, emptyList())
        }
        for (text in listOf("hii", "heyy", "Hello, Metis!")) submit(text, "13 blocks today")
        for (text in listOf("what u can do for me", "wat can u do", "kya kar sakte ho")) {
            submit(text, "I can check your schedule")
        }
        submit("thx", "welcome")
        submit("hi show my tasks", "lab report")
        submit("Heyy, show timetable for today", "Study 12")
        submit("hey, add task buy pens", "buy pens", create = true)
        submit("hi don't remind me at 8", "won’t")
        submit("heyy don't delete the lab report", "won’t")
        submit("hi do it", "Which request")
        submit("tomorrow", "What would you like")
    }

    @Test fun chatVoice() {
        val today = LocalDate.now()
        val repository = PersonalStorage.repository(ui.activity)
        runBlocking {
            repository.foundation.userProfile.save(SavedUserProfile("Mira", java.time.ZoneId.systemDefault().id,
                "en-IN", 1, false, true))
            listOf("lab report", "reading", "laundry").forEach { repository.saveTask(SavedTask(it)) }
            repository.timetable.replaceSchedule(listOf(
                ScheduleBlock("lab", today.dayOfWeek.value, 540, 600, "Circuits lab", ScheduleKind.LAB, true),
                ScheduleBlock("study", today.dayOfWeek.value, 1080, 1140, "Study group", ScheduleKind.CLASS, true)
            ), emptyList())
            for (day in 1L..3L) repository.progress.save(BlockCheckin(today.minusDays(day).toString(), "lab", true))
        }
        val scripts = listOf(
            "Hi", "Thanks!", "How are you?", "What can you do?", "What's my streak?",
            "Show my tasks", "Show timetable for today", "Play music", "Open Spotify", "What's the weather?",
            "do it", "tomorrow", "Don't delete the lab report", "Don't remind me at 8",
            "Add task review notes", "Remind me tomorrow to pack lunch|9|PM",
            "Move the lab report to tomorrow|8:30|AM", "Set an alarm for 7|PM",
            "Set a timer for 15 minutes", "Remind me tomorrow to read|cancel"
        )
        val output = File(ui.activity.filesDir, "voice.jsonl")
        output.writeText("")
        scripts.forEachIndexed { index, script ->
            ui.runOnIdle { vm.dismiss() }
            ui.waitForIdle()
            script.split('|').forEachIndexed { turn, input ->
                ui.runOnIdle { check(vm.submit(input, ShellDestination.AGENT)) }
                val state = runBlocking { withTimeout(30000) {
                    vm.uiState.first { !it.busy && it.turns.size == turn + 1 && it.result != null }
                } }
                val result = requireNotNull(state.result)
                check(result.completedActions.isEmpty() && state.parts.isEmpty())
                ui.waitForIdle()
                val messages = ui.onAllNodes(hasAnyAncestor(hasTestTag("request_result")), useUnmergedTree = true)
                    .fetchSemanticsNodes().flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() } }
                val buttons = ui.onAllNodesWithTag("reply_choice").fetchSemanticsNodes()
                    .flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
                check(result.proposals.all { it.requiresConfirmation })
                if (buttons.isNotEmpty() && index in 7..11) check(buttons.size in 2..3)
                val line = JSONObject().put("case", index + 1).put("input", input).put("reply", messages.last().text)
                    .put("options", JSONArray(buttons)).put("status", result.status.name)
                    .put("actions", JSONArray(result.proposals.map { it.action.type.name }))
                output.appendText("$line\n")
                if (index == 7 && buttons.isNotEmpty()) {
                    ui.onAllNodesWithTag("reply_choice")[0].performScrollTo().performClick()
                    ui.onNodeWithTag("composer_input").assertTextContains("Show my tasks")
                    check(vm.uiState.value.turns.size == 1)
                    ui.onNodeWithTag("composer_input").performTextClearance()
                }
            }
        }
    }
}
