@file:Suppress("MagicNumber") // Card dimensions and swipe animation.

package dev.metis.agent.presentation.navigation

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metis.agent.presentation.designsystem.liquidGlass
import kotlin.math.abs

private data class Suggestion(val prompt: String, val summary: String, val detail: String, val icon: ImageVector)

private val cards = listOf(
    Suggestion("Plan my day", "Find time for my priorities",
        "Build a plan around your tasks and the time you have available today.", Icons.Outlined.DateRange),
    Suggestion("What should I do?", "Choose what to tackle next",
        "Get a recommendation based on your open tasks, deadlines and priorities.", Icons.Outlined.Star),
    Suggestion("Show my tasks", "Review what is still open",
        "Check your saved tasks before deciding what to work on.", Icons.Outlined.CheckCircle),
    Suggestion("What should I do with 30 minutes?", "Make a short break count",
        "Look for a task that fits into the next half hour.", Icons.Outlined.DateRange),
)

private val cardShape = RoundedCornerShape(24.dp)

@Composable
internal fun SuggestionDeck(expanded: Boolean, onExpand: (Boolean) -> Unit, onDraft: (String) -> Unit) {
    // Start between repeated sets so a swipe works in either direction from the first card.
    val pager = rememberPagerState(initialPage = cards.size * 1000) { cards.size * 2000 }
    Box(Modifier.widthIn(max = 460.dp).fillMaxWidth().animateContentSize(tween(250))) {
        if (expanded) {
            Column(Modifier.testTag("suggestion_list"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(cards.size) { offset ->
                    val card = cards[(pager.currentPage + offset) % cards.size]
                    Surface(shape = cardShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Icon(card.icon, null, Modifier.size(32.dp))
                                Text(card.prompt, fontSize = 17.sp)
                            }
                            Text(card.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = {
                                onExpand(false)
                                onDraft(card.prompt)
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Use suggestion") }
                        }
                    }
                }
            }
        } else {
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.95f).height(46.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = cardShape) {}
            HorizontalPager(
                state = pager, pageSpacing = 10.dp,
                modifier = Modifier.padding(bottom = 11.dp).fillMaxWidth().testTag("suggestion_deck")
                    .pointerInput(Unit) {
                        var distance = 0f
                        detectVerticalDragGestures(
                            onDragStart = { distance = 0f },
                            onDragEnd = { if (distance < -24.dp.toPx()) onExpand(true) },
                        ) { change, dy ->
                            distance += dy
                            change.consume()
                        }
                    },
            ) { page ->
                val card = cards[page % cards.size]
                Surface(
                    onClick = { onDraft(card.prompt) },
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        val progress = abs(pager.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                        scaleX = 1f - progress * 0.05f
                        scaleY = 1f - progress * 0.1f
                        translationY = progress * 10.dp.toPx()
                        alpha = 1f - progress * 0.45f
                    }.liquidGlass(cardShape).semantics {
                        stateDescription = "Suggestion " + (page % cards.size + 1) + " of " + cards.size
                    },
                    color = Color.Transparent, shape = cardShape,
                ) {
                    Row(Modifier.heightIn(min = 68.dp).padding(start = 14.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(card.icon, null, Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(card.prompt, fontSize = 15.sp, lineHeight = 21.sp,
                                color = MaterialTheme.colorScheme.primary)
                            Text(card.summary, fontSize = 15.sp, lineHeight = 21.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onExpand(true) }) {
                            Icon(Icons.Outlined.KeyboardArrowUp, "Show all suggestions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
