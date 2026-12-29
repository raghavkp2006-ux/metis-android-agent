@file:Suppress("MagicNumber") // Sidebar dimensions and translucent gradient stops.

package dev.metis.agent.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metis.agent.presentation.designsystem.liquidGlass

private val pinned = listOf(Workspace.PROGRESS, Workspace.PROJECTS_GOALS, Workspace.PLAN, Workspace.MEMORY)
private val tools = listOf(Workspace.HABITS, Workspace.PEOPLE, Workspace.INSIGHTS,
    Workspace.ACTIVITY, Workspace.SETTINGS)

@Composable
internal fun MetisSidebar(
    current: Workspace, more: Boolean, chatTitle: String, navigate: (Workspace) -> Unit,
    showMore: () -> Unit, newChat: () -> Unit, canReset: Boolean, visible: Boolean,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    fun stopSearch() {
        searching = false
        query = ""
    }
    LaunchedEffect(visible) { if (!visible) stopSearch() }
    LaunchedEffect(query, searching) { if (searching) scroll.scrollTo(0) }
    BackHandler(enabled = searching && visible) { stopSearch() }
    val colors = MaterialTheme.colorScheme
    val glass = remember {
        Brush.horizontalGradient(listOf(Color(0xDC353535), Color(0xCF1E1E1E), Color(0xB8070707)))
    }
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Column(modifier.fillMaxSize().background(glass).safeDrawingPadding().imePadding()) {
            Column(Modifier.weight(1f).fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val fade = 32.dp.toPx().coerceAtMost(size.height / 2)
                    val bottom = Brush.verticalGradient(listOf(Color.Black, Color.Transparent),
                        startY = size.height - fade, endY = size.height)
                    val top = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = fade)
                    onDrawWithContent {
                        drawContent()
                        if (scroll.canScrollForward) drawRect(bottom, blendMode = BlendMode.DstIn)
                        if (scroll.canScrollBackward) drawRect(top, blendMode = BlendMode.DstIn)
                    }
                }
                .verticalScroll(scroll).padding(horizontal = 16.dp)
                .padding(top = if (searching) 12.dp else 56.dp, bottom = 16.dp)) {
                if (!searching) {
                    SidebarItems(current, more, chatTitle, navigate, showMore)
                } else {
                    SidebarMatches(query, chatTitle) {
                        stopSearch()
                        navigate(it)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (searching) {
                    SidebarSearch(query, { query = it }, ::stopSearch)
                } else {
                    Button(onClick = newChat, enabled = canReset, shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("new_chat")) {
                        Icon(Icons.Default.Edit, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("New", fontSize = 16.sp)
                    }
                    Row(Modifier.liquidGlass(CircleShape).width(104.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Search") }
                        IconButton(onClick = { navigate(Workspace.SETTINGS) }) {
                            Icon(Icons.Default.Settings, "Open settings")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarMatches(query: String, chatTitle: String, select: (Workspace) -> Unit) {
    val matches = Workspace.entries.filter { item ->
        item.title.contains(query.trim(), ignoreCase = true) ||
            item == Workspace.CHAT && chatTitle.contains(query.trim(), ignoreCase = true)
    }
    SidebarHeading(if (matches.isEmpty()) "No matches" else "Chat and workspaces")
    matches.forEach { item ->
        SidebarLink(item, if (item == Workspace.CHAT) chatTitle else item.title, false, select)
    }
}

@Composable
private fun SidebarItems(
    current: Workspace, more: Boolean, chatTitle: String, navigate: (Workspace) -> Unit, showMore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Shortcut("Home", !more && current == Workspace.CHAT, { navigate(Workspace.CHAT) }) {
        Icon(Icons.Outlined.Home, null, Modifier.size(28.dp))
    }
    Shortcut("Today", !more && current == Workspace.TODAY, { navigate(Workspace.TODAY) },
        Modifier.testTag("workspace_TODAY")) {
        Icon(Icons.Outlined.DateRange, null, Modifier.size(28.dp))
    }
    Shortcut("More", more, showMore) {
        val tint = LocalContentColor.current
        Canvas(Modifier.size(28.dp)) {
            for (x in listOf(8, 20)) for (y in listOf(8, 20)) {
                drawCircle(tint, 4.dp.toPx(), Offset(x.dp.toPx(), y.dp.toPx()),
                    style = Stroke(2.dp.toPx()))
            }
        }
    }
    SidebarHeading("Pinned")
    pinned.forEach { item ->
        SidebarLink(item, item.title, !more && current == item, navigate)
    }
    Text("See all", Modifier.fillMaxWidth().clickable(onClick = showMore).padding(12.dp),
        style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
    SidebarHeading("Chats")
    SidebarLink(Workspace.CHAT, chatTitle, false, navigate)
    SidebarHeading("Tools")
    tools.forEach { item -> SidebarLink(item, item.title, !more && current == item, navigate) }
}

@Composable
private fun Shortcut(label: String, active: Boolean, click: () -> Unit,
    modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides if (active) colors.primary else colors.onSurface) {
        Row(modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { selected = active }
            .clickable(onClick = click).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            icon()
            Text(label, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SidebarHeading(text: String) {
    Text(text, Modifier.padding(start = 12.dp, top = 26.dp, bottom = 16.dp),
        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
}

@Composable
private fun SidebarLink(item: Workspace, label: String, active: Boolean, navigate: (Workspace) -> Unit) {
    Text(label, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workspace_${item.name}")
        .clickable { navigate(item) }.padding(12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun SidebarSearch(query: String, update: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().liquidGlass(CircleShape).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
        BasicTextField(query, update, Modifier.weight(1f).padding(end = 16.dp).focusRequester(focus)
            .testTag("sidebar_search"), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text("Search", color = colors.onSurfaceVariant)
                    field()
                }
            })
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
