@file:Suppress("MagicNumber") // Responsive dimensions follow the approved UI contract.
package dev.metis.agent.presentation.navigation
import androidx.activity.compose.BackHandler
import dev.metis.agent.presentation.designsystem.liquidGlass
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.draw.blur
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.EntityReference
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.domain.storage.MemoryOrigin
import kotlinx.coroutines.launch
import java.util.UUID
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("CyclomaticComplexMethod") // Drawer/sidebar, workspace and reset rendering share one shell.
@Composable
internal fun MetisAppShell(
    state: ShellUiState, request: RequestUiState,
    onSelect: (Workspace) -> Unit, onDraft: (String) -> Unit, onSubmit: (InputSource) -> Unit,
    onNewChat: () -> Unit, onAccept: (ActionProposal) -> Unit, onUndo: (ActionReceipt) -> Unit,
    onReject: () -> Unit, onBack: () -> Unit, onPrivacy: () -> Unit,
    records: RecordsUiState, onReload: () -> Unit, onSearch: (String) -> Unit, onSearchMore: () -> Unit,
    onMemoryFilter: (MemoryOrigin?) -> Unit, onEntity: (EntityReference?) -> Unit,
    onFindContact: (String) -> Unit = {}, onContactChoice: (UUID, Int) -> Unit = { _, _ -> },
    onContactPermission: (UUID) -> Unit = {}, onCancelContact: () -> Unit = {},
    onContactSettings: () -> Unit = {},
    onActionPersonChoice: (Int) -> Unit = {}, onActionContactPermission: (UUID) -> Unit = {},
    onActionContactSkip: (UUID) -> Unit = {},
    onRejectProposal: ((ActionProposal) -> Unit)? = null,
    draftState: MutableState<String>? = null,
) {
    val fallbackDraft = rememberSaveable { mutableStateOf(state.draft) }
    val liveDraft = draftState ?: fallbackDraft
    LaunchedEffect(draftState, state.draft) {
        // Hosts without the composer-owned draft state still follow external draft changes.
        if (draftState == null && fallbackDraft.value != state.draft) fallbackDraft.value = state.draft
    }
    val voicePurpose = remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var sidebarExpanded by rememberSaveable { mutableStateOf(true) }
    var resetDialog by remember { mutableStateOf(false) }
    val savedPages = rememberSaveableStateHolder()
    var expanded by rememberSaveable(state.workspace, request.sessionId, more, request.turns.size) {
        mutableStateOf(false)
    }
    val chatScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(request.turns.size, request.sessionId) {
        // Sending is an explicit request to view the new turn, including from another workspace.
        chatScroll.requestScrollToItem(request.turns.size)
    }
    val reset: () -> Unit = {
        if (!request.accepting) {
            more = false
            scope.launch { drawer.close() }
            if (request.turns.isNotEmpty() || liveDraft.value.isNotBlank()) resetDialog = true else onNewChat()
        }
    }
    val navigate: (Workspace) -> Unit = {
        more = false
        onSelect(it)
        scope.launch { drawer.close() }
    }
    BackHandler(enabled = !drawer.isOpen && state.handlesBack, onBack = onBack)
    BackHandler(enabled = more && !drawer.isOpen) { more = false }
    BackHandler(enabled = expanded && !drawer.isOpen) { expanded = false }
    if (tools) ModalBottomSheet(onDismissRequest = { tools = false }) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("METIS", style = MaterialTheme.typography.titleLarge)
            Text("Temporary chat", color = MaterialTheme.colorScheme.onSurfaceVariant)
            DropdownMenuItem(text = { Text("New chat") }, enabled = !request.accepting,
                onClick = { tools = false; reset() })
            listOf("Plan my day", "What should I do?").forEach { prompt ->
                DropdownMenuItem(text = { Text(prompt) }, onClick = { tools = false; onDraft(prompt) })
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wide = constraints.maxWidth >= with(density) { 840.dp.roundToPx() }
        LaunchedEffect(wide) { if (wide && drawer.isOpen) drawer.close() }
        val showMore: () -> Unit = {
            more = true
            scope.launch { drawer.close() }
        }
        val overlay = !wide && (drawer.isOpen || drawer.targetValue == DrawerValue.Open)
        val title = request.turns.firstOrNull()?.text?.take(80) ?: "Temporary chat"
        ModalNavigationDrawer(
            scrimColor = Color.Transparent,
            drawerState = drawer,
            gesturesEnabled = !wide,
            drawerContent = {
                if (!wide) MetisSidebar(state.workspace, more, title, navigate, showMore, reset,
                    !request.accepting, overlay, Modifier.fillMaxSize().testTag("navigation_drawer"))
            },
        ) {
            Row(if (overlay) Modifier.fillMaxSize().blur(24.dp) else Modifier.fillMaxSize()) {
                if (wide && sidebarExpanded) PermanentDrawerSheet(
                    Modifier.width(320.dp).testTag("navigation_sidebar"),
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    MetisSidebar(state.workspace, more, title, navigate, showMore, reset, !request.accepting, true)
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        MetisTopBar(state.workspace, more, request.turns.isNotEmpty(), expanded, {
                            if (expanded) expanded = false
                            else if (wide) sidebarExpanded = !sidebarExpanded else scope.launch { drawer.open() }
                        }, { voicePurpose.value = true }, !request.busy)
                    },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            if (more) WorkspaceGrid(navigate) else Crossfade(
                                targetState = state.workspace, animationSpec = tween(180),
                                label = "workspace") { workspace ->
                            if (workspace == Workspace.CHAT && !state.privacyOpen) {
                                ChatWorkspace(request, onDraft, onAccept, onUndo, onReject,
                                    Modifier.widthIn(max = 800.dp).fillMaxSize(), chatScroll,
                                    onActionPersonChoice, onActionContactPermission, onActionContactSkip,
                                    onRejectProposal, expanded, { expanded = it })
                            } else savedPages.SaveableStateProvider(workspace.name) {
                                WorkspacePage(state.copy(workspace = workspace), records, onReload,
                                    onSearch, onSearchMore, onMemoryFilter,
                                    onDraft, onSelect, onPrivacy, onBack, onEntity,
                                    request.contactLookup, onFindContact, onContactChoice,
                                    onContactPermission, onCancelContact, onContactSettings,
                                    Modifier.widthIn(max = 1120.dp).fillMaxSize())
                            }
                            }
                        }
                        if (!more) Surface(color = MaterialTheme.colorScheme.background) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Box(Modifier.widthIn(max = 800.dp).fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 4.dp)) {
                                    MetisComposer(liveDraft, state.draft, onDraft, request, onSubmit,
                                        { tools = true }, voicePurpose)
                                }
                            }
                        }
                        if (!wide && !WindowInsets.isImeVisible) {
                            BottomTabs(state.workspace, more, navigate) { more = !more }
                        }
                    }
                }
            }
        }
    }
    if (resetDialog) AlertDialog(
        onDismissRequest = { resetDialog = false },
        title = { Text("New chat") },
        text = { Text("Starts a fresh temporary conversation. Your tasks, memories, people, projects and other " +
            "saved METIS data won't be affected.") },
        confirmButton = { TextButton(modifier = Modifier.testTag("confirm_new_chat"), enabled = !request.accepting,
            onClick = {
            resetDialog = false
            scope.launch { drawer.close() }
            onNewChat()
        }) { Text("New chat") } },
        dismissButton = { TextButton(onClick = { resetDialog = false }) { Text("Cancel") } },
    )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetisTopBar(workspace: Workspace, more: Boolean, conversation: Boolean, expanded: Boolean,
    onMenu: () -> Unit, onVoice: () -> Unit, canSpeak: Boolean) {
    TopAppBar(
        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 2.dp),
        title = {
            if (more) Text("More", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge)
            else if (workspace != Workspace.CHAT || conversation) Column(Modifier.padding(start = 10.dp)) {
                Text(workspace.title, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("screen_title"))
                if (workspace == Workspace.CHAT) Text("Temporary chat",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        navigationIcon = {
            if (expanded) IconButton(onClick = onMenu, modifier = Modifier.liquidGlass(CircleShape)) {
                Icon(Icons.Default.Close, "Close suggestions")
            } else HeaderButton("Open navigation", onMenu, true, Modifier.testTag("open_navigation"))
        },
        actions = { if (!more) HeaderButton("Voice input", onVoice, canSpeak) },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun HeaderButton(label: String, click: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, enabled = enabled, shape = CircleShape, color = Color.Transparent,
        modifier = modifier.size(48.dp).liquidGlass(CircleShape).semantics { contentDescription = label }) {
        Canvas(Modifier.fillMaxSize()) {
            val ink = if (enabled) colors.onSurface else colors.outline
            fun line(x: Int, y: Int, endX: Int, endY: Int) = drawLine(ink,
                Offset(x.dp.toPx(), y.dp.toPx()), Offset(endX.dp.toPx(), endY.dp.toPx()),
                2.dp.toPx(), StrokeCap.Round)
            if (label == "Open navigation") {
                line(16, 20, 25, 20)
                line(16, 28, 26, 28)
                drawCircle(colors.primary, 4.dp.toPx(), Offset(31.dp.toPx(), 19.dp.toPx()))
            } else {
                line(17, 22, 17, 27)
                line(22, 16, 22, 32)
                line(27, 19, 27, 28)
                line(32, 22, 32, 26)
            }
        }
    }
}

@Composable
private fun BottomTabs(workspace: Workspace, more: Boolean, navigate: (Workspace) -> Unit, onMore: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(60.dp).padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        val destinations = listOf(Workspace.CHAT, Workspace.TODAY, Workspace.PROGRESS)
        listOf("Home", "Today", "Progress", "More").forEachIndexed { index, label ->
            val tab = destinations.getOrNull(index)
            val active = if (tab == null) more || workspace !in destinations else !more && workspace == tab
            IconButton(onClick = {
                if (tab == null) onMore() else navigate(tab)
            }, modifier = Modifier.size(70.dp, 48.dp).semantics {
                contentDescription = label
                selected = active
            }) {
                Surface(shape = CircleShape, modifier = Modifier.size(62.dp, 38.dp)
                    .then(if (active) Modifier.liquidGlass(CircleShape) else Modifier),
                    color = Color.Transparent) {
                    val tint = if (active) colors.primary else colors.onSurfaceVariant
                    Box(contentAlignment = Alignment.Center) {
                        TabIcon(index, active, tint)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(index: Int, active: Boolean, tint: Color) {
    if (index < 2) Icon(if (index == 0) Icons.Default.Home else Icons.Default.DateRange,
        null, tint = tint)
    else if (index == 2) Canvas(Modifier.size(24.dp)) {
        listOf(9, 15, 20).forEachIndexed { i, height ->
            val x = (5 + i * 7).dp.toPx()
            drawLine(tint, Offset(x, 21.dp.toPx()), Offset(x, (22 - height).dp.toPx()),
                4.dp.toPx(), StrokeCap.Round)
        }
    }
    else Canvas(Modifier.size(24.dp)) {
        for (x in listOf(7, 17)) for (y in listOf(7, 17)) {
            val point = Offset(x.dp.toPx(), y.dp.toPx())
            if (active) drawCircle(tint, 4.dp.toPx(), point)
            else drawCircle(tint, 3.dp.toPx(), point, style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun WorkspaceGrid(navigate: (Workspace) -> Unit) {
    Column(Modifier.widthIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Workspace.entries.filterNot { it == Workspace.CHAT || it == Workspace.TODAY }.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { item ->
                    Surface(onClick = { navigate(item) }, modifier = Modifier.weight(1f)
                        .liquidGlass(MaterialTheme.shapes.large), shape = MaterialTheme.shapes.large,
                        color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Text(item.title)
                            Icon(item.icon(), null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

private fun Workspace.icon(): ImageVector = when (this) {
    Workspace.CHAT -> Icons.AutoMirrored.Filled.Send
    Workspace.TODAY -> Icons.Default.Home
    Workspace.PROGRESS -> Icons.Default.Star
    Workspace.HABITS -> Icons.Default.CheckCircle
    Workspace.PLAN -> Icons.Default.DateRange
    Workspace.MEMORY -> Icons.Default.Favorite
    Workspace.PEOPLE -> Icons.Default.Person
    Workspace.PROJECTS_GOALS -> Icons.Default.Star
    Workspace.INSIGHTS -> Icons.Default.Info
    Workspace.ACTIVITY -> Icons.AutoMirrored.Filled.List
    Workspace.SETTINGS -> Icons.Default.Settings
}
