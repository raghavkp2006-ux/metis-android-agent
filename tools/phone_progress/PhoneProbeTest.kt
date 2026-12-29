package dev.metis.agent

import dev.metis.agent.domain.contacts.ContactCandidate
import dev.metis.agent.domain.contacts.ContactMatcher
import dev.metis.agent.domain.contacts.ContactsResolver
import dev.metis.agent.domain.storage.SavedPerson
import dev.metis.agent.domain.storage.SavedTask
import dev.metis.agent.platform.ContactsPermissionPolicy
import dev.metis.agent.presentation.navigation.requestModelFor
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
        seed()
        val context = ui.activity.applicationContext
        val source = InstrumentationRegistry.getInstrumentation().context.assets
        val cases = JSONArray(source.open("conversations.json").bufferedReader().use { it.readText() })
        val output = File(ui.activity.filesDir, "turns.tsv")
        output.writeText("case\tinput\tstatus\tmessage\tactions\n")
        for (i in 0 until cases.length()) {
            vm = ui.runOnIdle { requestModelFor(context, ContactsPermissionPolicy(context), resolver) }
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
}
