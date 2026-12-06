package dev.spawnkit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spawnkit.ai.AccountClient
import dev.spawnkit.ai.AccountService
import dev.spawnkit.ai.AgentModel
import dev.spawnkit.ai.KoogModel
import dev.spawnkit.app.CreatorModeState
import dev.spawnkit.app.LocalCreatorMode
import dev.spawnkit.app.StudioDimens
import dev.spawnkit.app.StudioTheme
import dev.spawnkit.app.account.AccountIntent
import dev.spawnkit.app.account.AccountScreen
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.app.account.sharedHttpClient
import dev.spawnkit.app.assistant.AssistantPanel
import dev.spawnkit.app.assistant.AssistantState
import dev.spawnkit.app.assistant.SecretStore
import dev.spawnkit.app.assistant.rememberSecretStore
import dev.spawnkit.app.images.rememberImagePicker
import dev.spawnkit.app.persistence.AccountProjectsDialog
import dev.spawnkit.app.persistence.CloudProjects
import dev.spawnkit.app.persistence.LocalCloudProjects
import dev.spawnkit.app.persistence.NewGameAi
import dev.spawnkit.app.persistence.ProjectAction
import dev.spawnkit.app.persistence.ProjectDialogs
import dev.spawnkit.app.persistence.ProjectMenu
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.app.release.ReleaseManager
import dev.spawnkit.app.release.ReleasePlatform
import dev.spawnkit.app.release.rememberReleasePlatform
import dev.spawnkit.app.ui.Button
import dev.spawnkit.app.ui.FilterChip
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.app.ui.StudioTabs
import dev.spawnkit.app.ui.TextButton
import dev.spawnkit.app.ui.WarningIcon
import dev.spawnkit.app.ui.listRow
import dev.spawnkit.editing.ImageAsset
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.presets.GamePresets

/** Tabs of the expanded layout's right panel; the assistant comes first (C13b). */
private enum class SidePanel { Assistant, Properties, Rules }

/** Tabs of the compact layout, the assistant first (C13b). */
private val CompactTabs = listOf("AI", "Add", "Scene", "Object", "Rules")

/** Below this width the builder uses the compact (phone) layout. */
private val CompactWidth = 880.dp
private val ToolbarControlsWidth = 360.dp
private val ToolbarTitleRoom = 120.sp

/** The SpawnKit builder. One composable, two layouts: compact for phones and expanded for tablets and desktops. */
@Composable
fun EditorScreen(
    state: EditorState = remember { EditorState() },
    modifier: Modifier = Modifier,
    projectSession: ProjectSession? = null,
    releasePlatform: ReleasePlatform = rememberReleasePlatform(),
    secrets: SecretStore = rememberSecretStore(),
    liveModel: (String) -> AgentModel = { KoogModel.anthropic(it) },
    // null: the real client. The web Studio shares its server's origin, so its session is an HttpOnly cookie.
    accountService: ((String) -> AccountService)? = null,
    launch: String = "",
    initialTemplate: String? = null,
    initialAccount: AccountIntent? = null,
    browser: Boolean = false,
    defaultServer: String = "",
    creatorMode: CreatorModeState? = null,
) {
    val modes = creatorMode ?: remember(secrets) { CreatorModeState(secrets) }
    // Build it myself (#139): AI stays hidden until the creator asks for it with the small Ask AI button.
    // Opened by Ask AI or a build in this mode; switching mode starts closed, so Build it myself hides the tab again.
    var aiOpen by remember(modes.mode) { mutableStateOf(false) }
    val showAi = !modes.plain || aiOpen
    var releasing by remember { mutableStateOf(false) }
    var accountIntent by remember { mutableStateOf(initialAccount) }
    val scope = rememberCoroutineScope()
    // A saved sign-in shows from the first frame; the server check runs after.
    val accounts =
        remember(secrets) {
            val service = accountService ?: { address: String -> AccountClient(address, sharedHttpClient, cookieSession = browser) }
            AccountState(secrets, scope, service, defaultServer = defaultServer)
        }
    LaunchedEffect(accounts) { accounts.start() }
    val assistant =
        remember(state, secrets) { AssistantState(state, secrets, scope, liveModel, accounts::hostedChoice, accounts::photoForge) }
    val openAccount: (AccountIntent) -> Unit = { accountIntent = it }
    val signInForAi: (() -> Unit)? = if (browser && !accounts.signedIn) ({ openAccount(AccountIntent.Generate) }) else null
    val cloud = remember(accounts, projectSession) { projectSession?.let { CloudProjects(accounts, it, scope) } }
    val openRelease = {
        if (browser && !accounts.signedIn) accountIntent = AccountIntent.Release else releasing = true
    }
    val ready = projectSession?.recovery == null
    LaunchedEffect(ready, projectSession) {
        if (!ready || projectSession == null) return@LaunchedEffect
        val preset = GamePresets.all.firstOrNull { it.id == initialTemplate }
        when {
            preset != null -> projectSession.startNew(preset, openLevel = true)

            initialTemplate != null ||
                launch == "templates" ||
                launch == "ai" -> projectSession.chooseNew()

            launch == "open" -> projectSession.request(ProjectAction.Open)

            launch == "wizard" -> projectSession.openWizard()
        }
    }
    // Bumped to bring the assistant forward, for example when New game hands it a description (C13b).
    var assistantFocus by remember { mutableIntStateOf(0) }
    val openAi: () -> Unit = {
        aiOpen = true
        assistantFocus++
    }
    val buildRequest = projectSession?.buildRequest
    LaunchedEffect(buildRequest) {
        val request = projectSession?.takeBuildRequest() ?: return@LaunchedEffect
        aiOpen = true
        assistantFocus++
        if (request.replay) {
            assistant.watchReplay()
        } else {
            assistant.prompt = request.prompt
            assistant.ask()
        }
    }
    StudioTheme {
        CompositionLocalProvider(LocalAccounts provides accounts, LocalCloudProjects provides cloud, LocalCreatorMode provides modes) {
            BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                if (maxWidth < CompactWidth) {
                    CompactLayout(
                        state,
                        projectSession,
                        assistant,
                        assistantFocus,
                        openAccount,
                        openRelease,
                        signInForAi,
                        assets = launch == "assets",
                        startWithTools = initialTemplate == null,
                        ai = AiPlace(showAi, modes.plain, openAi),
                    )
                } else {
                    ExpandedLayout(
                        state,
                        projectSession,
                        assistant,
                        assistantFocus,
                        openAccount,
                        openRelease,
                        signInForAi,
                        AiPlace(showAi, modes.plain, openAi),
                    )
                }
            }
        }
        if (projectSession != null) {
            ProjectDialogs(
                projectSession,
                NewGameAi(
                    ready = !assistant.needsSignIn,
                    signIn = { openAccount(AccountIntent.Generate) },
                    signInFromWizard = { openAccount(AccountIntent.Wizard) },
                ),
            )
        }
        cloud?.let { AccountProjectsDialog(it) }
        if (releasing) {
            ReleaseManager(
                state,
                releasePlatform,
                accounts,
                visible = accountIntent != AccountIntent.Release,
                signIn = { openAccount(AccountIntent.Release) },
                close = { releasing = false },
            )
        }
        accountIntent?.let { intent ->
            val next: (() -> Unit)? =
                when (intent) {
                    AccountIntent.SaveProject -> cloud?.let { { it.save() } }
                    AccountIntent.OpenProject -> cloud?.let { { it.choose() } }
                    AccountIntent.Release -> ({ releasing = true })
                    AccountIntent.Wizard -> projectSession?.let { { it.resumeWizard() } }
                    else -> null
                }
            AccountScreen(
                accounts,
                when {
                    browser -> "a secure browser cookie that page scripts can't read"
                    secrets.persistent -> secrets.where
                    else -> "memory until you close Studio"
                },
                intent,
                onContinue =
                    next?.let { action ->
                        {
                            accountIntent = null
                            action()
                        }
                    },
                backLabel = if (releasing && intent == AccountIntent.Release) "Back to Release Manager" else "Back to editor",
            ) { accountIntent = null }
        }
    }
}

@Composable
private fun ExpandedLayout(
    state: EditorState,
    session: ProjectSession?,
    assistant: AssistantState,
    assistantFocus: Int,
    onAccount: (AccountIntent) -> Unit,
    onRelease: () -> Unit,
    signInForAi: (() -> Unit)?,
    ai: AiPlace,
) {
    var scenePanelOpen by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        Toolbar(state, compact = false, session, onAccount, onRelease, ai.askButton())
        Row(Modifier.weight(1f)) {
            if (scenePanelOpen) {
                Panel(Modifier.width(StudioDimens.LeftColumn).fillMaxHeight().testTag("scene-tools")) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Add objects", Modifier.weight(1f))
                            ToolButton(ToolIcon.ChevronLeft, "Hide scene tools", enabled = true, tag = "scene-tools-hide") {
                                scenePanelOpen = false
                            }
                        }
                        Palette(state, Modifier.weight(0.5f))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.weight(0.5f).verticalScroll(rememberScrollState())) {
                            SectionTitle("Scenes")
                            SceneList(state, Modifier.padding(horizontal = 6.dp))
                            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            SectionTitle("In this scene")
                            Hierarchy(state, Modifier.padding(horizontal = 6.dp), scrolls = false)
                        }
                    }
                }
            } else {
                Panel(Modifier.fillMaxHeight()) {
                    ToolButton(ToolIcon.ChevronRight, "Show scene tools", enabled = true, tag = "scene-tools-show") {
                        scenePanelOpen = true
                    }
                }
            }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Stage(compact = false, marks = state.play == null, Modifier.weight(1f).fillMaxWidth()) { Viewport(state) }
                StatusBar(state, session)
            }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Panel(Modifier.width(StudioDimens.RightPanel).fillMaxHeight()) {
                var chosen by remember { mutableStateOf(if (ai.plain) SidePanel.Properties else SidePanel.Assistant) }
                // Selecting an object opens its properties, so manual editing works as before (C13b).
                LaunchedEffect(state.selection) { if (state.selection != null) chosen = SidePanel.Properties }
                LaunchedEffect(assistantFocus) { if (assistantFocus > 0) chosen = SidePanel.Assistant }
                val askAi = { prompt: String ->
                    assistant.prompt = prompt
                    ai.open()
                    chosen = SidePanel.Assistant
                }
                val panels = SidePanel.entries.filter { ai.shown || it != SidePanel.Assistant }
                val panel = chosen.takeIf { it in panels } ?: SidePanel.Properties
                Column {
                    StudioTabs(
                        panels.map { if (it == SidePanel.Assistant) "AI" else it.name },
                        panels.indexOf(panel),
                        { chosen = panels[it] },
                        panels.map { "panel:${it.name}" },
                        Modifier.fillMaxWidth(),
                    )
                    when (panel) {
                        SidePanel.Properties -> {
                            Inspector(state, Modifier.weight(1f), onAskAi = askAi)
                        }

                        SidePanel.Rules -> {
                            RulesPanel(state, Modifier.weight(1f), onAskAi = askAi)
                        }

                        SidePanel.Assistant -> {
                            AssistantPanel(assistant, Modifier.weight(1f), signInForAi) { onAccount(AccountIntent.Generate) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactLayout(
    state: EditorState,
    session: ProjectSession?,
    assistant: AssistantState,
    assistantFocus: Int,
    onAccount: (AccountIntent) -> Unit,
    onRelease: () -> Unit,
    signInForAi: (() -> Unit)?,
    assets: Boolean,
    startWithTools: Boolean,
    ai: AiPlace,
) {
    // Tabs are chosen by name: in Build it myself, AI is not among them until the creator asks for it (#139).
    var chosen by remember { mutableStateOf(if (assets || ai.plain) "Add" else "AI") }
    var expanded by remember { mutableStateOf(startWithTools) }
    LaunchedEffect(assistantFocus) {
        if (assistantFocus == 0) return@LaunchedEffect
        chosen = "AI"
        expanded = true
    }
    val askAi = { prompt: String ->
        assistant.prompt = prompt
        ai.open()
        chosen = "AI"
        expanded = true
    }
    val tabs = if (ai.shown) CompactTabs else CompactTabs - "AI"
    val tab = tabs.indexOf(chosen).takeIf { it >= 0 } ?: tabs.indexOf("Add")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Up to 40 % of the screen and 360 dp for every tab: the kit, the inspector and the rule editor hold forms that
        // need the room as much as the conversation does, and the stage keeps the larger share.
        val panelHeight = (maxHeight * 0.40f).coerceAtMost(360.dp)
        val stackToolbar = maxWidth < ToolbarControlsWidth + with(LocalDensity.current) { ToolbarTitleRoom.toDp() }
        Column(Modifier.fillMaxSize()) {
            Toolbar(state, compact = true, session, onAccount, onRelease, ai.askButton(), stackTools = stackToolbar)
            Stage(compact = true, marks = state.play == null, Modifier.weight(1f).fillMaxWidth()) {
                Viewport(state, touchControls = true)
            }
            StatusBar(state, session)
            if (state.play == null) {
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StudioTabs(
                                tabs,
                                tab,
                                {
                                    chosen = tabs[it]
                                    expanded = true
                                },
                                tabs.map { "tab:$it" },
                                Modifier.weight(1f),
                            )
                            TextButton(
                                { expanded = !expanded },
                                Modifier.size(48.dp).testTag("panel-toggle").semantics {
                                    contentDescription = if (expanded) "Collapse tools" else "Expand tools"
                                },
                                contentPadding = PaddingValues(0.dp),
                            ) { StudioIcon(if (expanded) ToolIcon.Down else ToolIcon.Up) }
                        }
                        if (expanded) {
                            Box(Modifier.height(panelHeight).fillMaxWidth().testTag("tools-panel")) {
                                when (tabs[tab]) {
                                    "AI" -> {
                                        AssistantPanel(assistant, Modifier.fillMaxSize(), signInForAi) {
                                            onAccount(AccountIntent.Generate)
                                        }
                                    }

                                    "Add" -> {
                                        Palette(state)
                                    }

                                    "Scene" -> {
                                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                            SceneList(state)
                                            SectionTitle("In this scene")
                                            Hierarchy(state, scrolls = false)
                                        }
                                    }

                                    "Object" -> {
                                        Inspector(state, Modifier.fillMaxSize(), onAskAi = askAi)
                                    }

                                    else -> {
                                        RulesPanel(state, Modifier.fillMaxSize(), onAskAi = askAi)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Toolbar(
    state: EditorState,
    compact: Boolean,
    session: ProjectSession?,
    onAccount: (AccountIntent) -> Unit,
    onRelease: () -> Unit,
    onAskAi: (() -> Unit)? = null,
    stackTools: Boolean = false,
) {
    val divider = MaterialTheme.colorScheme.outlineVariant
    val selected = state.selection?.let(state.scene::find)
    var choosingScene by remember(state.projectGeneration, state.sceneId, selected?.id) { mutableStateOf(false) }
    val editing = state.play == null
    val spacing = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
    val useObjectMenu = compact && session != null
    Surface(Modifier.testTag("toolbar"), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = StudioDimens.TopBar)
                .drawBehind {
                    val line = 1.dp.toPx()
                    drawRect(divider, Offset(0f, size.height - line), Size(size.width, line))
                }.padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (stackTools) 4.dp else 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
                if (!stackTools && session != null) ProjectMenu(session, compact, onRelease, onAccount)
                Text(
                    state.project.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = if (compact) 6.dp else 12.dp).testTag("game-name"),
                    maxLines = if (compact) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!stackTools) {
                    ToolbarTools(state, onAskAi, useObjectMenu) { choosingScene = true }
                }
                Button(
                    {
                        if (editing) state.startPlay() else state.stopPlay()
                    },
                    Modifier.heightIn(min = 48.dp).testTag(if (editing) "play" else "stop"),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    StudioIcon(if (editing) ToolIcon.Play else ToolIcon.Stop)
                    Spacer(Modifier.width(7.dp))
                    Text(if (editing) "Play" else "Stop", maxLines = 1, softWrap = false)
                }
            }
            if (stackTools) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
                    if (session != null) ProjectMenu(session, compact, onRelease, onAccount)
                    ToolbarTools(state, onAskAi, useObjectMenu) { choosingScene = true }
                }
            }
        }
    }
    if (choosingScene && selected != null && state.play == null) {
        MoveToSceneDialog(state, selected) { choosingScene = false }
    }
}

@Composable
private fun ToolbarTools(
    state: EditorState,
    onAskAi: (() -> Unit)?,
    useObjectMenu: Boolean,
    chooseScene: () -> Unit,
) {
    if (state.play != null) {
        FilterChip(state.showBoxes, { state.showBoxes = !state.showBoxes }, { Text("Boxes") }, Modifier.testTag("show-boxes"))
        return
    }
    if (onAskAi != null) {
        ToolButton(ToolIcon.Sparkle, "Ask AI", enabled = true, tag = "ask-ai", onClick = onAskAi)
    }
    // Undo/redo availability lives in the editor, so subscribe to every revision explicitly.
    state.revision
    ToolButton(ToolIcon.Undo, "Undo", enabled = state.editor.undoLabel != null, tag = "undo") { state.undo() }
    ToolButton(ToolIcon.Redo, "Redo", enabled = state.editor.redoLabel != null, tag = "redo") { state.redo() }
    if (useObjectMenu) {
        CompactObjectMenu(state, chooseScene)
    } else {
        ToolButton(ToolIcon.Copy, "Duplicate", enabled = state.selection != null, tag = "duplicate") { state.duplicateSelection() }
        ToolButton(ToolIcon.Delete, "Delete", enabled = state.selection != null, tag = "delete") { state.deleteSelection() }
        MoreMenu(state, chooseScene)
    }
}

@Composable
private fun ToolButton(
    icon: ToolIcon,
    description: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick,
        enabled = enabled,
        modifier =
            Modifier
                .size(48.dp)
                .testTag(tag)
                .semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp),
    ) {
        StudioIcon(icon)
    }
}

@Composable
private fun CompactObjectMenu(
    state: EditorState,
    chooseScene: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolButton(ToolIcon.More, "Object actions", enabled = state.play == null, tag = "object-menu") { expanded = true }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Duplicate object") },
                enabled = state.selection != null,
                modifier = Modifier.testTag("duplicate"),
                onClick = {
                    expanded = false
                    state.duplicateSelection()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete object") },
                enabled = state.selection != null,
                modifier = Modifier.testTag("delete"),
                onClick = {
                    expanded = false
                    state.deleteSelection()
                },
            )
            ObjectActionItems(state, chooseScene) { expanded = false }
        }
    }
}

@Composable
private fun MoreMenu(
    state: EditorState,
    chooseScene: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolButton(ToolIcon.More, "More actions", enabled = state.play == null, tag = "more-menu") { expanded = true }
        DropdownMenu(expanded, { expanded = false }) { ObjectActionItems(state, chooseScene) { expanded = false } }
    }
}

@Composable
private fun ObjectActionItems(
    state: EditorState,
    chooseScene: () -> Unit,
    close: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text("Copy object") },
        enabled = state.selection != null,
        modifier = Modifier.testTag("copy"),
        onClick = {
            close()
            state.copySelection()
        },
    )
    DropdownMenuItem(
        text = { Text("Paste object") },
        enabled = state.canPaste,
        modifier = Modifier.testTag("paste"),
        onClick = {
            close()
            state.paste()
        },
    )
    DropdownMenuItem(
        text = { Text("Move object to scene…") },
        enabled = state.selection != null && state.project.scenes.size > 1,
        modifier = Modifier.testTag("move-object-to-scene"),
        onClick = {
            close()
            chooseScene()
        },
    )
    DropdownMenuItem(
        text = { Text("Play from here") },
        modifier = Modifier.testTag("play-from-here"),
        onClick = {
            close()
            state.brush = null
            state.playFromHere = true
        },
    )
}

@Composable
private fun MoveToSceneDialog(
    state: EditorState,
    objectToMove: ObjectDoc,
    close: () -> Unit,
) {
    val scenes = state.project.scenes
    val nameCounts = scenes.groupingBy { it.name }.eachCount()
    AlertDialog(
        onDismissRequest = close,
        modifier = Modifier.testTag("move-object-dialog"),
        title = { Text("Move ${objectToMove.name} to scene") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (objectToMove.parent != null) Text("The object will leave its current group.")
                scenes.forEachIndexed { index, scene ->
                    if (scene.id != state.sceneId) {
                        val name = if (nameCounts.getValue(scene.name) == 1) scene.name else "${scene.name} (scene ${index + 1})"
                        OutlinedButton(
                            {
                                close()
                                state.moveSelectionToScene(scene.id)
                            },
                            Modifier.fillMaxWidth().testTag("move-object-to-scene:${scene.id}"),
                        ) { Text(name) }
                    }
                }
            }
        },
        confirmButton = { TextButton(close, Modifier.testTag("move-object-cancel")) { Text("Cancel") } },
    )
}

@Composable
private fun Palette(
    state: EditorState,
    modifier: Modifier = Modifier,
) {
    val picker = rememberImagePicker()
    val editing = state.play == null
    var renaming by remember { mutableStateOf<ImageAsset?>(null) }
    val accounts = LocalAccounts.current
    var forging by remember { mutableStateOf(false) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (LocalCreatorMode.current?.plain == true) FirstLevelGuide(state)
        KitShelf(state, enabled = editing)
        // The design's tray: two even columns of 48 dp outlined buttons (C19).
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in DefaultPresets.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (preset in row) {
                        OutlinedButton(
                            { state.add(preset) },
                            Modifier.weight(1f).testTag("add:${preset.name}"),
                            enabled = editing,
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (picker != null) {
                // The Image piece: choose a picture on this device, then it appears in the scene (C15b).
                OutlinedButton(
                    {
                        picker.pick { result ->
                            result
                                .onSuccess { picked -> picked?.let { state.importImage(it.name, it.png, place = true) } }
                                .onFailure { state.message = it.message ?: "This picture could not be imported" }
                        }
                    },
                    Modifier.testTag("add:Image"),
                    enabled = editing,
                ) { Text("Image…") }
                // Character Forge needs a signed-in account on a server that offers it (ADR-0013).
                if (accounts?.signedIn == true && accounts.status?.characterAvailable == true) {
                    OutlinedButton(
                        { forging = true },
                        Modifier.testTag("add:Character"),
                        enabled = editing,
                    ) { Text("Character from photo…") }
                }
            }
        }
        if (picker != null || state.project.images.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Images in this game", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                if (picker != null) {
                    TextButton(
                        {
                            picker.pick { result ->
                                result
                                    .onSuccess { picked -> picked?.let { state.importImage(it.name, it.png) } }
                                    .onFailure { state.message = it.message ?: "This picture could not be imported" }
                            }
                        },
                        Modifier.testTag("image-import"),
                        enabled = editing,
                    ) { Text("Import…") }
                }
            }
            for (image in state.project.images) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(image.name, Modifier.weight(1f), maxLines = 1)
                    TextButton({ state.addImageObject(image.id) }, Modifier.testTag("image-add:${image.name}"), enabled = editing) {
                        Text("Add")
                    }
                    TextButton({ renaming = image }, Modifier.testTag("image-rename:${image.name}"), enabled = editing) { Text("Rename") }
                    TextButton(
                        { state.applyCatalog("remove_image", mapOf("image" to image.id)) },
                        Modifier.testTag("image-remove:${image.name}"),
                        enabled = editing,
                    ) { Text("Remove") }
                }
            }
        }
    }
    renaming?.let { image -> RenameImage(state, image) { renaming = null } }
    if (forging && accounts != null && picker != null) CharacterForgeDialog(state, accounts, picker) { forging = false }
}

@Composable
private fun RenameImage(
    state: EditorState,
    image: ImageAsset,
    close: () -> Unit,
) {
    var name by remember { mutableStateOf(image.name) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Name this image") },
        text = {
            OutlinedTextField(
                name,
                { name = it.take(80) },
                Modifier.testTag("image-name"),
                singleLine = true,
                label = { Text("Image name") },
            )
        },
        confirmButton = {
            Button(
                {
                    state.applyCatalog("rename_image", mapOf("image" to image.id, "name" to name))
                    close()
                },
                Modifier.testTag("image-name-done"),
            ) { Text("Done") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}

/**
 * The scene's objects as an indented list. Tap a row to select it. Hold a row and drag it onto another to move it
 * into that group, or below the last row to move it back to the top level; the `move_into` operation keeps it where
 * it is on screen (C15).
 */
@Composable
private fun Hierarchy(
    state: EditorState,
    modifier: Modifier = Modifier,
    scrolls: Boolean = true,
) {
    val rows = remember(state.revision, state.sceneId) { flatten(state.scene.objects) }
    if (rows.isEmpty()) {
        Text(
            "Your scene is empty. Add an object to start.",
            Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val currentRows by rememberUpdatedState(rows)
    // Each row's top and bottom in root coordinates, so a drag can tell which row it is over.
    val bounds = remember(state.sceneId) { mutableStateMapOf<String, Pair<Float, Float>>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var pointerY by remember { mutableFloatStateOf(0f) }

    fun over(): ObjectDoc? =
        dragging?.let { moving ->
            currentRows
                .firstOrNull { (obj, _) ->
                    obj.id != moving &&
                        bounds[obj.id]?.let { (top, bottom) -> pointerY in top..bottom } == true
                }?.first
        }

    fun drop() {
        val moving = dragging ?: return
        val target = over()
        dragging = null
        val lowest = currentRows.mapNotNull { bounds[it.first.id]?.second }.maxOrNull() ?: return
        val obj = state.scene.find(moving) ?: return
        when {
            target != null && target.id != obj.parent -> state.moveInto(moving, target.id)
            target == null && pointerY > lowest && obj.parent != null -> state.moveInto(moving, null)
        }
    }
    val target = over()
    // On phones the list sits inside the Scene tab's own scroll, so it does not scroll by itself: one scroll, and every
    // row can be scrolled into view.
    val scrolling = if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(modifier.then(scrolling).testTag("hierarchy")) {
        rows.forEach { (obj, depth) ->
            key(obj.id) {
                val selected = obj.id == state.selection
                Text(
                    obj.name,
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            val top = it.positionInRoot().y
                            bounds[obj.id] = top to top + it.size.height
                        }.pointerInput(obj.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { at ->
                                    dragging = obj.id
                                    pointerY = (bounds[obj.id]?.first ?: 0f) + at.y
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    pointerY += amount.y
                                },
                                onDragEnd = { drop() },
                                onDragCancel = { dragging = null },
                            )
                        }.listRow(selected, dropTarget = obj.id == target?.id, dragging = obj.id == dragging)
                        .heightIn(min = 48.dp)
                        .clickable { state.selection = obj.id }
                        .padding(start = (12 + depth * 16).dp, top = 12.dp, bottom = 12.dp, end = 12.dp)
                        .testTag("object:${obj.name}"),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Text(
            "Hold and drag an object onto another to group them.",
            Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Objects in hierarchy order with their depth. */
private fun flatten(objects: List<ObjectDoc>): List<Pair<ObjectDoc, Int>> {
    val result = mutableListOf<Pair<ObjectDoc, Int>>()

    fun visit(
        parent: String?,
        depth: Int,
    ) {
        for (obj in objects.filter { it.parent == parent }) {
            result += obj to depth
            visit(obj.id, depth + 1)
        }
    }
    visit(null, 0)
    return result
}

@Composable
private fun StatusBar(
    state: EditorState,
    session: ProjectSession?,
) {
    val problem = if (state.play != null) playProblem(state) else state.message
    val text =
        when {
            state.play != null -> problem ?: "Playing — press Stop to return to editing. Changes made while playing are not kept."
            state.message != null -> state.message.orEmpty()
            state.selection != null -> "Drag to move · pinch or scroll to zoom · drag empty space to pan"
            else -> "Tap an object to select it · ${state.scene.objects.size} objects in ${state.scene.name}"
        }
    val divider = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(divider, Offset.Zero, Size(size.width, line))
                if (session == null) drawRect(divider, Offset(0f, size.height - line), Size(size.width, line))
            }.padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (problem != null) WarningIcon()
        Text(
            text,
            Modifier.weight(1f).testTag("status"),
            style = MaterialTheme.typography.bodySmall,
            color = if (problem != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
    if (session != null) {
        Text(
            session.status,
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .drawBehind {
                    val line = 1.dp.toPx()
                    drawRect(divider, Offset(0f, size.height - line), Size(size.width, line))
                }.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                .testTag("project-status"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        title,
        modifier.padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 7.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun Panel(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Surface(modifier, color = MaterialTheme.colorScheme.surface) { content() }
}

/** A rule problem while playing, naming its object. Re-read on every presented frame. */
private fun playProblem(state: EditorState): String? {
    state.play?.frame
    return state.playProblem()
}

/**
 * Where AI is in the builder (#139): whether its tab is [shown], whether the creator chose Build it myself ([plain]),
 * and how to bring it forward.
 */
private class AiPlace(
    val shown: Boolean,
    val plain: Boolean,
    val open: () -> Unit,
) {
    /** The top bar's Ask AI button, in Build it myself only. */
    fun askButton(): (() -> Unit)? = if (plain) open else null
}
