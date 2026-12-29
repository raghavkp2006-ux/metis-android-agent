package dev.metis.agent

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
        return "${(returned-start)/1e6},${(end-start)/1e6},${state.result?.status},$actions"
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
        val source = InstrumentationRegistry.getInstrumentation().context.assets
        val rows = JSONArray(source.open("phrases.json").bufferedReader().use { it.readText() })
        check(rows.length() == 230 && NluIntentClassifier.ML_FALLBACK_ENABLED)
        val output = File(ui.activity.filesDir, "proposals.csv")
        output.writeText("index,submit_ms,result_ms,status,proposals\n")
        for (i in 0 until rows.length()) {
            output.appendText("${i+1}," + send(rows.getString(i)) + "\n")
        }
        check(NluIntentClassifier.getOrCreate { null } != null) { "ML asset never loaded" }
    }
}
