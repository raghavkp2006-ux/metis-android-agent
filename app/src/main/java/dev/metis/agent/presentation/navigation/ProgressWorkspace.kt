@file:Suppress("MagicNumber")

package dev.metis.agent.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.metis.agent.PersonalStorage
import dev.metis.agent.data.storage.HabitCount
import dev.metis.agent.data.storage.BlockCheckin
import dev.metis.agent.data.storage.LocalPersonalRepository
import dev.metis.agent.domain.storage.DailyProgress
import dev.metis.agent.domain.storage.ProgressHistory
import dev.metis.agent.domain.storage.ScheduleBlock
import dev.metis.agent.domain.storage.ScheduleKind
import dev.metis.agent.presentation.designsystem.MetisCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class Dashboard(val history: ProgressHistory, val schedule: List<ScheduleBlock>)

private fun LocalPersonalRepository.dashboard() = combine(
    progress.tasks(), progress.habits(), progress.checkins(), timetable.observeBlocks(),
    flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            val now = Instant.now()
            val day = now.atZone(zone).toLocalDate()
            emit(day to zone)
            delay((day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - now.toEpochMilli())
                .coerceIn(1L, 60_000L))
        }
    }.distinctUntilChanged(),
) { tasks, habits, marks, schedule, clock ->
    val (today, zone) = clock
    Dashboard(progressHistory(today, zone, tasks, habits, marks), schedule.filter {
        it.weekday == today.dayOfWeek.value && it.kind != ScheduleKind.FREE
    }.sortedBy { it.startMin })
}.flowOn(Dispatchers.Default)

internal fun progressHistory(
    today: LocalDate, zone: ZoneId, tasks: List<Long>, habits: List<HabitCount>, marks: List<BlockCheckin>,
): ProgressHistory {
    val completed = tasks.groupingBy { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.eachCount()
    val ticks = habits.associate { LocalDate.parse(it.day) to it.total }
    val blocks = marks.groupBy { LocalDate.parse(it.day) }
    val days = (completed.keys + ticks.keys + blocks.keys).associateWith { date ->
        DailyProgress(completed[date] ?: 0, ticks[date] ?: 0,
            blocks[date].orEmpty().associate { it.blockId to it.done })
    }
    return ProgressHistory(today, days)
}

@Composable
internal fun ProgressWorkspace(onSelect: (Workspace) -> Unit) {
    val context = LocalContext.current
    val repository = remember { PersonalStorage.repository(context) }
    val scope = rememberCoroutineScope()
    var dashboard by remember { mutableStateOf<Dashboard?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        failed = false
        repository.dashboard().catch { failed = true }.collect { dashboard = it }
    }
    if (failed) {
        Text("Could not update progress. Check your saved data and try again.")
        TextButton(onClick = { retry++ }) { Text("Reload") }
    } else if (dashboard == null) Text("Loading progress...")
    else dashboard?.let { model ->
        val date = model.history.today
        val day = model.history[date]
        DailyCard(date, day, onSelect)
        BlockList(model.schedule, day, saving, onSelect) { id, done ->
            saving = true
            scope.launch {
                try {
                    if (date == LocalDate.now()) {
                        if (done == null) repository.progress.clear(date.toString(), id)
                        else repository.progress.save(BlockCheckin(date.toString(), id, done))
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: android.database.SQLException) {
                    failed = true
                } finally {
                    saving = false
                }
            }
        }
        Heatmap(model.history)
        ReviewCard(model.history)
    }
}

private val shortDate = DateTimeFormatter.ofPattern("MMM d")

@Composable
private fun DailyCard(date: LocalDate, day: DailyProgress, onSelect: (Workspace) -> Unit) {
    MetisCard {
        Text("Today  /  ${date.format(shortDate)}", style = MaterialTheme.typography.labelLarge)
        Text("${day.total} completed", style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary)
        Text("${day.tasks} tasks   /   ${day.habits} habits   /   ${day.done} blocks")
        TextButton(onClick = { onSelect(Workspace.HABITS) }) { Text("Check in on habits") }
    }
}

@Composable
private fun BlockList(schedule: List<ScheduleBlock>, day: DailyProgress, saving: Boolean,
    onSelect: (Workspace) -> Unit, mark: (String, Boolean?) -> Unit) {
    MetisCard {
        Text("Timetable", style = MaterialTheme.typography.titleLarge)
        val open = schedule.count { it.id !in day.blocks }
        Text("${day.done} done   /   ${day.skipped} skipped   /   $open left")
        if (schedule.isEmpty()) {
            Text("No blocks scheduled today.")
            TextButton(onClick = { onSelect(Workspace.SETTINGS) }) { Text("Manage timetable") }
        } else Text("Tap a selected status to clear it.", style = MaterialTheme.typography.bodySmall)
        schedule.forEach { block ->
            Text(block.title, style = MaterialTheme.typography.titleMedium)
            Text("${timeLabel(block.startMin)} - ${timeLabel(block.endMin)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true, false).forEach { done ->
                    val selected = day.blocks[block.id] == done
                    val label = if (done) "Done" else "Skipped"
                    FilterChip(selected, { mark(block.id, if (selected) null else done) },
                        label = { Text(label) }, enabled = !saving,
                        modifier = Modifier.semantics { contentDescription = "$label, ${block.title}" })
                }
            }
        }
    }
}

private fun timeLabel(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
private fun Heatmap(history: ProgressHistory) {
    val today = history.today
    val start = today.minusDays(today.dayOfWeek.value - 1L).minusWeeks(12)
    val colors = MaterialTheme.colorScheme
    val shades = listOf(colors.surfaceVariant, Color(0xFFABE4BE), Color(0xFF64C792),
        Color(0xFF239969), Color(0xFF096643))
    MetisCard {
        Text("Activity", style = MaterialTheme.typography.titleLarge)
        Text("Current streak  ${history.current}d    /    Best  ${history.best}d",
            color = colors.primary, style = MaterialTheme.typography.titleMedium)
        Text("Complete a task, habit or block each day to keep your streak going.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(start.format(shortDate))
            Text(today.format(shortDate))
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(7) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("MTWTFSS"[row].toString(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                    repeat(13) { week ->
                        val date = start.plusDays(row + week * 7L)
                        val count = history[date].total
                        val color = if (date > today) Color.Transparent else shades[count.coerceAtMost(4)]
                        Box(Modifier.weight(1f).aspectRatio(1f).background(color, RoundedCornerShape(4.dp))
                            .semantics { if (date <= today) contentDescription = "$date, $count completed" })
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("0")
            shades.forEach { shade ->
                Box(Modifier.size(14.dp).background(shade, RoundedCornerShape(3.dp)))
            }
            Text("4+ completed")
        }
    }
}

@Composable
private fun ReviewCard(history: ProgressHistory) {
    val week = history.review()
    val change = week.total - history.review(history.today.minusWeeks(1)).total
    val difference = if (change > 0) "+$change" else change.toString()
    MetisCard {
        Text("Weekly review", style = MaterialTheme.typography.titleLarge)
        Text("${week.start.format(shortDate)} - ${history.today.format(shortDate)}")
        Text("${week.total} completed on ${week.active} of 7 days",
            style = MaterialTheme.typography.titleMedium)
        Text("$difference compared with the previous 7 days")
        Text("${week.days.sumOf { it.tasks }} tasks   /   ${week.days.sumOf { it.habits }} habits")
        Text("${week.days.sumOf { it.done }} blocks done   /   ${week.days.sumOf { it.skipped }} skipped")
        val label = DateTimeFormatter.ofPattern("EEE, MMM d")
        week.days.forEachIndexed { index, day ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(week.start.plusDays(index.toLong()).format(label))
                Text("${day.total} completed")
            }
        }
    }
}
