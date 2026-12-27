@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)

package com.clearhome.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInHorizontally
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

private val EdgePadding = 58.dp
private val TileWidth = 152.dp
private val TileGap = 20.dp
private val TileShape = RoundedCornerShape(14.dp)
private const val COLUMNS = 5
private const val FADE_MS = 400

/** Soft shadow behind text, so it stays readable on any background picture. */
private val TextShadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 2f), blurRadius = 8f)

@Composable
fun LauncherScreen(
    repo: AppRepository,
    updater: Updater,
    homePresses: Int,
    inputPresses: Int,
    onLaunch: (String) -> Unit,
    onAppInfo: (String) -> Unit,
    onSettings: () -> Unit,
    onSwitchInput: (InputEntry) -> Unit,
) {
    val apps = repo.apps
    val pinnedPkgs = repo.pinned.orEmpty()
    val hidden = repo.hidden
    val pinnedApps = remember(apps, pinnedPkgs) {
        val byPkg = apps.associateBy { it.packageName }
        pinnedPkgs.mapNotNull { byPkg[it] }
    }
    val otherApps = remember(apps, pinnedPkgs, hidden) {
        apps.filter { it.packageName !in pinnedPkgs && it.packageName !in hidden }
    }
    val hiddenApps = remember(apps, hidden) { apps.filter { it.packageName in hidden } }
    val inputs = repo.inputs

    // The Inputs panel: the entries you chose, or by default Live TV, the HDMI inputs and USB.
    // Everything that can go in the Inputs menu: the TV's inputs, plus USB Player.
    val panelCandidates = remember(apps, inputs) {
        val byPkg = apps.associateBy { it.packageName }
        inputs.map { GridEntry.Input(it) } +
            AppRepository.PANEL_APPS.mapNotNull { byPkg[it] }.map { GridEntry.App(it) }
    }
    val panelKeys = repo.panelKeys ?: AppRepository.defaultPanel(inputs)
    val panelEntries = remember(panelCandidates, panelKeys) {
        val byKey = panelCandidates.associateBy { it.key }
        panelKeys.mapNotNull { byKey[it] }
    }

    // The grid: your chosen favourites first (Live TV, HDMI inputs, Hulu, History, ESPN), then every other app.
    // If you've rearranged it with "Move Apps", your order wins; new apps go at the end.
    val gridOrder = repo.gridOrder
    // Inputs work like apps: they're in the grid unless they're in Junk.
    val gridInputs = remember(inputs, hidden) { inputs.filter { it.key !in hidden } }
    val junkEntries = remember(hiddenApps, inputs, hidden) {
        inputs.filter { it.key in hidden }.map { GridEntry.Input(it) } + hiddenApps.map { GridEntry.App(it) }
    }
    val gridEntries = remember(otherApps, gridInputs, gridOrder) {
        val candidates = otherApps.map { GridEntry.App(it) } + gridInputs.map { GridEntry.Input(it) }
        val byKey = candidates.associateBy { it.key }
        val first = AppRepository.gridFirst(inputs).mapNotNull { byKey[it] }
        val firstKeys = first.map { it.key }.toSet()
        val default = first +
            gridInputs.filter { it.key !in firstKeys }.map { GridEntry.Input(it) } +
            otherApps.filter { it.packageName !in firstKeys }.map { GridEntry.App(it) } +
            GridEntry.Junk
        if (gridOrder == null) default
        else {
            val pos = gridOrder.withIndex().associate { it.value to it.index }
            default.sortedBy { pos[it.key] ?: Int.MAX_VALUE }
        }
    }

    /** True while "Move Apps" is on. [movingKey] is the tile you've picked up, if any. */
    var arranging by remember { mutableStateOf(false) }
    var movingKey by remember { mutableStateOf<String?>(null) }

    /** True while the app you're carrying sits over the Junk folder: OK drops it in. */
    var overJunk by remember { mutableStateOf(false) }
    var showJunk by remember { mutableStateOf(false) }
    var inputMenuFor by remember { mutableStateOf<InputEntry?>(null) }
    val junkFocus = remember { FocusRequester() }

    /** False: the home page with the main apps. True: the full-screen grid of every other app. */
    var showAll by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var movingPkg by remember { mutableStateOf<String?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var showInputs by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showEditInputs by remember { mutableStateOf(false) }

    // One focus handle per main app, so coming back from the grid lands on the app you left.
    val pinnedFocus = remember { HashMap<String, FocusRequester>() }
    fun focusFor(pkg: String) = pinnedFocus.getOrPut(pkg) { FocusRequester() }
    var lastPinned by remember { mutableStateOf<String?>(null) }
    val gridFirst = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    // With nothing in the top row there's nothing to show on the home page, so go straight to the grid.
    LaunchedEffect(repo.loaded, pinnedApps.isEmpty()) {
        if (repo.loaded && pinnedApps.isEmpty()) showAll = true
    }

    // Move focus whenever the page changes (and once at start).
    LaunchedEffect(showAll, repo.loaded) {
        if (!repo.loaded) return@LaunchedEffect
        withFrameNanos { }
        try {
            if (showAll) {
                gridFirst.requestFocus()
            } else {
                val target = lastPinned?.takeIf { it in pinnedPkgs } ?: pinnedApps.firstOrNull()?.packageName
                if (target != null) focusFor(target).requestFocus()
            }
        } catch (_: IllegalStateException) {
        }
    }

    /** Puts focus back on the page after the Inputs panel closes. */
    fun refocus() {
        scope.launch {
            withFrameNanos { }
            try {
                if (showAll) Unit // the grid keeps the tile you were on
                else (lastPinned ?: pinnedApps.firstOrNull()?.packageName)?.let { focusFor(it).requestFocus() }
            } catch (_: IllegalStateException) {
            }
        }
    }

    // The remote's Input button (caught by InputKeyService): open the Inputs panel, or close it if open.
    LaunchedEffect(inputPresses) {
        if (inputPresses == 0) return@LaunchedEffect
        if (showInputs) {
            showInputs = false
            refocus()
        } else {
            showInputs = true
        }
    }

    /** Moves the grid tile [key] by [delta] places (±1 sideways, ±a row up/down) and saves the order. */
    fun moveInGrid(key: String, delta: Int) {
        val keys = gridEntries.map { it.key }.toMutableList()
        val from = keys.indexOf(key)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, keys.lastIndex)
        if (to == from) return
        // Carrying an app onto the Junk folder: first stop over it (OK drops it in),
        // the next arrow press carries on past.
        if (keys[to] == GridEntry.Junk.key && key != GridEntry.Junk.key && !overJunk) {
            overJunk = true
            return
        }
        overJunk = false
        keys.removeAt(from)
        keys.add(to, key)
        repo.saveGridOrder(keys)
        // Keep the tile you're carrying on screen.
        scope.launch {
            val visible = gridState.layoutInfo.visibleItemsInfo
            if (visible.none { it.index == to }) gridState.animateScrollToItem(to)
        }
    }

    fun startArranging() {
        arranging = true
        movingKey = null
        scope.launch {
            gridState.scrollToItem(0)
            withFrameNanos { }
            try { gridFirst.requestFocus() } catch (_: IllegalStateException) { }
        }
    }

    fun stopArranging() {
        arranging = false
        movingKey = null
        movingPkg = null
        overJunk = false
    }

    /** Puts down the tile you're carrying: into Junk if it's over the Junk folder. */
    fun dropCarried() {
        val key = movingKey
        movingKey = null
        if (overJunk && key != null) {
            overJunk = false
            repo.hide(key)
            scope.launch {
                withFrameNanos { }
                try { junkFocus.requestFocus() } catch (_: IllegalStateException) { }
            }
        }
    }

    fun goHome(resetToFirst: Boolean) {
        movingPkg = null
        stopArranging()
        if (resetToFirst) lastPinned = pinnedApps.firstOrNull()?.packageName
        if (showAll && pinnedApps.isNotEmpty()) {
            showAll = false
            scope.launch { gridState.scrollToItem(0) }
        } else if (resetToFirst) {
            lastPinned?.let { pkg ->
                try { focusFor(pkg).requestFocus() } catch (_: IllegalStateException) { }
            }
        }
    }

    LaunchedEffect(homePresses) { if (homePresses > 0) goHome(resetToFirst = true) }
    BackHandler { if (arranging) stopArranging() else goHome(resetToFirst = false) }

    val scrollSpec = rememberCalmScroll()

    ProvideTextStyle(TextStyle(fontFamily = Fonts.sans)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
            // The remote's Input button isn't hooked: the TV always shows its own Input bar for it,
            // so Clear Home's panel opens from "All Inputs" in the app grid instead.
        ) {
            Background(repo.background, dimmed = showAll)

            CompositionLocalProvider(LocalBringIntoViewSpec provides scrollSpec) {
                // ---------- Home page ----------
                AnimatedVisibility(
                    visible = !showAll,
                    enter = fadeIn(tween(FADE_MS)) + slideInVertically(tween(FADE_MS, easing = FastOutSlowInEasing)) { -it / 12 },
                    exit = fadeOut(tween(FADE_MS)) + slideOutVertically(tween(FADE_MS, easing = FastOutSlowInEasing)) { -it / 12 },
                ) {
                    Box(Modifier.fillMaxSize()) {
                        NameTag(Modifier.align(Alignment.TopStart).padding(top = 30.dp, start = EdgePadding))
                        TopCorner(Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = EdgePadding))

                        LazyRow(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(bottom = 48.dp)
                                // Down from the main apps opens the full app grid.
                                .onPreviewKeyEvent { event ->
                                    if (event.key == Key.DirectionDown && movingPkg == null) {
                                        if (event.type == KeyEventType.KeyDown) showAll = true
                                        true
                                    } else false
                                },
                            contentPadding = PaddingValues(horizontal = EdgePadding, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(TileGap),
                        ) {
                            items(pinnedApps, key = { it.packageName }) { app ->
                                val carried = movingPkg == app.packageName
                                AppTile(
                                    app = app,
                                    moving = carried,
                                    modifier = Modifier
                                        .animateItem()
                                        .width(TileWidth)
                                        .focusRequester(focusFor(app.packageName))
                                        .then(
                                            if (carried) {
                                                gridMoveKeys(
                                                    onMove = { delta -> repo.move(app.packageName, delta) },
                                                    onDrop = { movingPkg = null },
                                                    rowStep = 0,
                                                )
                                            } else Modifier
                                        ),
                                    onFocused = { lastPinned = app.packageName },
                                    onClick = {
                                        if (arranging) movingPkg = app.packageName else onLaunch(app.packageName)
                                    },
                                    onLongClick = { menuFor = app },
                                    onMove = { delta -> repo.move(app.packageName, delta) },
                                    onMoveDone = { movingPkg = null },
                                )
                            }
                        }

                        VersionTag(Modifier.align(Alignment.BottomEnd).padding(end = EdgePadding, bottom = 22.dp))
                        if (arranging) MoveHint(movingPkg != null, Modifier.align(Alignment.TopCenter).padding(top = 140.dp))
                    }
                }

                // ---------- Full-screen app grid ----------
                AnimatedVisibility(
                    visible = showAll,
                    enter = fadeIn(tween(FADE_MS)) +
                        slideInVertically(tween(FADE_MS, easing = FastOutSlowInEasing)) { it / 10 } +
                        scaleIn(tween(FADE_MS, easing = FastOutSlowInEasing), initialScale = 0.97f),
                    exit = fadeOut(tween(FADE_MS)) +
                        slideOutVertically(tween(FADE_MS, easing = FastOutSlowInEasing)) { it / 10 } +
                        scaleOut(tween(FADE_MS, easing = FastOutSlowInEasing), targetScale = 0.97f),
                ) {
                    var focusedIndex by remember { mutableIntStateOf(0) }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(COLUMNS),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxSize()
                            // Up from the first row goes back to the home page.
                            .onPreviewKeyEvent { event ->
                                if (event.key == Key.DirectionUp && focusedIndex < COLUMNS && pinnedApps.isNotEmpty() && movingKey == null) {
                                    if (event.type == KeyEventType.KeyDown) showAll = false
                                    true
                                } else false
                            },
                        contentPadding = PaddingValues(horizontal = EdgePadding, vertical = 56.dp),
                        horizontalArrangement = Arrangement.spacedBy(TileGap),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(gridEntries, key = { _, entry -> entry.key }) { index, entry ->
                            val carried = movingKey == entry.key
                            val tileModifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .then(if (index == 0) Modifier.focusRequester(gridFirst) else Modifier)
                                .then(
                                    if (carried) {
                                        gridMoveKeys(
                                            onMove = { delta -> moveInGrid(entry.key, delta) },
                                            onDrop = { dropCarried() },
                                        )
                                    } else Modifier
                                )
                            when (entry) {
                                // TCL's Media Player looks like an input tile, called USB.
                                is GridEntry.App if entry.app.packageName in SpecialTiles -> InputTile(
                                    input = SpecialTiles.getValue(entry.app.packageName),
                                    moving = carried,
                                    modifier = tileModifier,
                                    onFocused = { focusedIndex = index },
                                    onClick = {
                                        if (arranging) movingKey = entry.key else onLaunch(entry.app.packageName)
                                    },
                                    onLongClick = { if (!arranging) menuFor = entry.app },
                                )
                                is GridEntry.App -> AppTile(
                                    app = entry.app,
                                    moving = carried,
                                    modifier = tileModifier,
                                    onFocused = { focusedIndex = index },
                                    onClick = {
                                        if (arranging) movingKey = entry.key else onLaunch(entry.app.packageName)
                                    },
                                    onLongClick = { if (!arranging) menuFor = entry.app },
                                    onMove = {},
                                    onMoveDone = {},
                                )
                                is GridEntry.Input -> InputTile(
                                    input = entry.input,
                                    moving = carried,
                                    modifier = tileModifier,
                                    onFocused = { focusedIndex = index },
                                    onClick = {
                                        if (arranging) movingKey = entry.key else onSwitchInput(entry.input)
                                    },
                                )
                                GridEntry.Junk -> JunkFolderTile(
                                    entries = junkEntries,
                                    count = junkEntries.size,
                                    moving = carried,
                                    dropTarget = overJunk,
                                    modifier = tileModifier.focusRequester(junkFocus),
                                    onFocused = { focusedIndex = index },
                                    onClick = { if (arranging) movingKey = entry.key else showJunk = true },
                                )
                            }
                        }

                        val base = gridEntries.size
                        // One folder holding Settings, All Inputs and Move Apps.
                        item(key = "edit-folder") {
                            EditFolderTile(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (base == 0) Modifier.focusRequester(gridFirst) else Modifier),
                                onClick = { showEdit = true },
                                onFocused = { focusedIndex = base },
                                updateReady = updater.state is Updater.State.Available,
                            )
                        }
                    }
                    if (arranging) {
                        MoveHint(
                            carrying = movingKey != null,
                            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                            overJunk = overJunk,
                        )
                    }
                }
            }

            menuFor?.let { app ->
                val pkg = app.packageName
                val isPinned = pkg in pinnedPkgs
                val isHidden = pkg in hidden
                val options = buildList {
                    if (isPinned) {
                        if (pinnedPkgs.size > 1) add("Move" to { movingPkg = pkg })
                        add("Remove from Top Row" to { repo.unpin(pkg) })
                    } else if (!isHidden) {
                        add("Add to Top Row" to { repo.pin(pkg) })
                    }
                    if (isHidden) add("Take out of Junk" to { repo.unhide(pkg) }) else add("Move to Junk" to { repo.hide(pkg) })
                    add("App Info" to { onAppInfo(pkg) })
                }
                AppMenu(title = app.label, options = options, onDismiss = { menuFor = null })
            }

            if (showEdit) {
                EditMenu(
                    arranging = arranging,
                    hasInputs = panelCandidates.isNotEmpty(),
                    onSettings = { showEdit = false; onSettings() },
                    onInputs = { showEdit = false; showEditInputs = true },
                    onMoveApps = {
                        showEdit = false
                        if (arranging) { stopArranging(); refocus() } else startArranging()
                    },
                    update = updater.state,
                    onUpdate = {
                        scope.launch { if (updater.state is Updater.State.Available || updater.state is Updater.State.Installing) updater.install() else updater.check() }
                    },
                    onDismiss = { showEdit = false; refocus() },
                )
            }

            if (showJunk) {
                JunkPanel(
                    entries = junkEntries,
                    onLaunch = { showJunk = false; onLaunch(it) },
                    onSwitchInput = { showJunk = false; onSwitchInput(it) },
                    onMenu = { menuFor = it },
                    onInputMenu = { inputMenuFor = it },
                    onDismiss = { showJunk = false; refocus() },
                )
            }

            inputMenuFor?.let { input ->
                AppMenu(
                    title = input.label,
                    options = listOf("Take out of Junk" to { repo.unhide(input.key) }),
                    onDismiss = { inputMenuFor = null },
                )
            }

            if (showEditInputs) {
                EditInputsPanel(
                    candidates = panelCandidates,
                    chosen = panelKeys,
                    onChange = { repo.savePanelKeys(it) },
                    onDismiss = { showEditInputs = false; refocus() },
                )
            }

            if (showInputs) {
                InputsPanel(
                    entries = panelEntries,
                    onPick = { entry ->
                        showInputs = false
                        when (entry) {
                            is GridEntry.Input -> onSwitchInput(entry.input)
                            is GridEntry.App -> onLaunch(entry.app.packageName)
                            GridEntry.Junk -> Unit
                        }
                    },
                    onDismiss = {
                        showInputs = false
                        refocus()
                    },
                )
            }
        }
    }
}

/**
 * Keys for a grid tile you've picked up in "Move Apps": arrows move it (a whole row for up/down),
 * OK or Back puts it down. Only a full press (down then up) drops it, so the press that picked it
 * up doesn't drop it straight away.
 */
@Composable
private fun gridMoveKeys(onMove: (Int) -> Unit, onDrop: () -> Unit, rowStep: Int = COLUMNS): Modifier {
    var dropPressed by remember { mutableStateOf(false) }
    return Modifier.onPreviewKeyEvent { event ->
        val down = event.type == KeyEventType.KeyDown
        when (event.key) {
            Key.DirectionLeft -> { if (down) onMove(-1); true }
            Key.DirectionRight -> { if (down) onMove(1); true }
            Key.DirectionUp -> { if (down && rowStep > 0) onMove(-rowStep); true }
            Key.DirectionDown -> { if (down && rowStep > 0) onMove(rowStep); true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Back, Key.Escape -> {
                if (down) dropPressed = true
                else if (dropPressed) { dropPressed = false; onDrop() }
                true
            }
            else -> false
        }
    }
}

/** How TCL's Media Player is drawn: as a USB input tile. */
private val UsbInput = InputEntry(
    id = "usb",
    label = "USB",
    portName = "USB",
    kind = InputEntry.Kind.USB,
    connected = true,
)

/** How the Google Play Store is drawn: an "App Store" tile in the same style. */
private val StoreInput = InputEntry(
    id = "store",
    label = "App Store",
    portName = "App Store",
    kind = InputEntry.Kind.STORE,
    connected = true,
)

/** Apps drawn as clean Clear Home tiles instead of their own banners. */
private val SpecialTiles = mapOf(
    "com.tcl.ui_mediaCenter" to UsbInput,
    AppRepository.PLAY_STORE to StoreInput,
)

/** An item in the app grid: an app, or one of the TV's inputs. */
private sealed interface GridEntry {
    val key: String

    data class App(val app: AppEntry) : GridEntry {
        override val key: String get() = app.packageName
    }

    data class Input(val input: InputEntry) : GridEntry {
        override val key: String get() = input.key
    }

    /** The Junk folder: apps you don't want in the grid. */
    data object Junk : GridEntry {
        override val key: String get() = "folder:junk"
    }
}

/** The line along the top while Move Apps is on. */
@Composable
private fun MoveHint(carrying: Boolean, modifier: Modifier, overJunk: Boolean = false) {
    Text(
        text = when {
            overJunk -> "Press OK to put it in Junk  ·  or keep moving"
            carrying -> "Use the arrows to move it  ·  OK to put it down"
            else -> "Pick an app with OK to move it  ·  Back when done"
        },
        color = Color.White,
        fontSize = 16.sp,
        textAlign = TextAlign.Center,
        style = TextStyle(fontFamily = Fonts.sans, shadow = TextShadow),
        modifier = modifier,
    )
}

/** The Junk folder tile: a frosted box with up to four of its apps' icons, like a phone folder. */
@Composable
private fun JunkFolderTile(
    entries: List<GridEntry>,
    count: Int,
    moving: Boolean,
    dropTarget: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val labelAlpha by animateFloatAsState(if (moving || dropTarget) 1f else 0f, tween(220), label = "label")
    val grow by animateFloatAsState(if (dropTarget) 1.12f else 1f, tween(200), label = "grow")
    val wiggle = if (moving) {
        rememberInfiniteTransition(label = "wiggle")
            .animateFloat(-1.5f, 1.5f, infiniteRepeatable(tween(130), RepeatMode.Reverse), label = "wiggle")
    } else null
    Column(
        modifier.graphicsLayer { rotationZ = wiggle?.value ?: 0f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer { scaleX = grow; scaleY = grow }
                .onFocusChanged {
                    if (it.isFocused != isFocused) isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (dropTarget) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
                focusedContainerColor = Color.White.copy(alpha = 0.26f),
                focusedContentColor = Color.White,
            ),
            border = ClickableSurfaceDefaults.border(
                border = if (dropTarget) Border(BorderStroke(2.dp, Color.White), shape = TileShape) else Border.None,
                focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.7f)), shape = TileShape),
            ),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 14.dp)),
        ) {
            // A trash can with JUNK written on it.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(Color(0xFF555A64), Color(0xFF22252B)))),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 58.dp, height = 66.dp)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val sw = 3.dp.toPx()
                        val white = Color.White
                        // Handle and lid.
                        drawRoundRect(
                            white, Offset(w * 0.36f, 0f), Size(w * 0.28f, h * 0.12f),
                            CornerRadius(3.dp.toPx()), style = Stroke(sw),
                        )
                        drawLine(white, Offset(w * 0.04f, h * 0.16f), Offset(w * 0.96f, h * 0.16f), sw * 1.3f, StrokeCap.Round)
                        // Can body, a little narrower at the bottom.
                        drawPath(Path().apply {
                            moveTo(w * 0.12f, h * 0.24f)
                            lineTo(w * 0.88f, h * 0.24f)
                            lineTo(w * 0.8f, h * 0.98f)
                            lineTo(w * 0.2f, h * 0.98f)
                            close()
                        }, white.copy(alpha = 0.92f))
                    }
                    Text(
                        text = "JUNK",
                        color = Color(0xFF2A2D33),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.align(Alignment.Center).padding(top = 11.dp),
                    )
                }
                if (count > 0) {
                    Text(
                        text = "$count",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFF453A))
                            .padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Text(
            text = if (dropTarget) "Drop in Junk" else if (count == 0) "Junk" else "Junk ($count)",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(fontFamily = Fonts.sans, shadow = TextShadow),
            modifier = Modifier
                .padding(top = 12.dp)
                .graphicsLayer { alpha = labelAlpha },
        )
    }
}

/** The opened Junk folder: a frosted box of the apps inside. Hold OK on one to take it out. */
@Composable
private fun JunkPanel(
    entries: List<GridEntry>,
    onLaunch: (String) -> Unit,
    onSwitchInput: (InputEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    onInputMenu: (InputEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val apps = entries
    val first = remember { FocusRequester() }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = visible,
                enter = scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.8f) + fadeIn(tween(200)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .clip(RoundedCornerShape(34.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFA3A3A40), Color(0xFA1C1C20))))
                        .padding(start = 36.dp, end = 36.dp, top = 28.dp, bottom = 20.dp),
                ) {
                    Text(
                        text = "Junk",
                        color = Color.White,
                        style = TextStyle(fontFamily = Fonts.sans, fontWeight = FontWeight.Medium, fontSize = 26.sp),
                    )
                    Text(
                        text = if (apps.isEmpty()) "Nothing here yet. In Move Apps, carry an app onto Junk and press OK."
                        else "Hold OK on an app to take it out of Junk",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.height(if (apps.size > 4) 420.dp else 210.dp),
                        horizontalArrangement = Arrangement.spacedBy(TileGap),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                            val tileModifier = Modifier
                                .fillMaxWidth()
                                .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                            when (entry) {
                                is GridEntry.App if entry.app.packageName in SpecialTiles -> InputTile(
                                    input = SpecialTiles.getValue(entry.app.packageName),
                                    moving = false,
                                    modifier = tileModifier,
                                    onFocused = {},
                                    onClick = { onLaunch(entry.app.packageName) },
                                    onLongClick = { onMenu(entry.app) },
                                )
                                is GridEntry.App -> AppTile(
                                    app = entry.app,
                                    moving = false,
                                    modifier = tileModifier,
                                    onFocused = {},
                                    onClick = { onLaunch(entry.app.packageName) },
                                    onLongClick = { onMenu(entry.app) },
                                    onMove = {},
                                    onMoveDone = {},
                                )
                                is GridEntry.Input -> InputTile(
                                    input = entry.input,
                                    moving = false,
                                    modifier = tileModifier,
                                    onFocused = {},
                                    onClick = { onSwitchInput(entry.input) },
                                    onLongClick = { onInputMenu(entry.input) },
                                )
                                GridEntry.Junk -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(apps.isEmpty()) {
        withFrameNanos { }
        try { first.requestFocus() } catch (_: IllegalStateException) { }
    }
}

/** A grid tile for a TV input (Live TV, HDMI 2...): a small screen icon and its name. */
@Composable
private fun InputTile(
    input: InputEntry,
    moving: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val labelAlpha by animateFloatAsState(if (moving) 1f else 0f, tween(220), label = "label")
    val wiggle = if (moving) {
        rememberInfiniteTransition(label = "wiggle")
            .animateFloat(-1.5f, 1.5f, infiniteRepeatable(tween(130), RepeatMode.Reverse), label = "wiggle")
    } else null
    val colors = inputColors(input.kind)
    Column(
        modifier.graphicsLayer { rotationZ = wiggle?.value ?: 0f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onFocusChanged {
                    if (it.isFocused != isFocused) isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = colors.last(),
                contentColor = Color.White,
                focusedContainerColor = colors.last(),
                focusedContentColor = Color.White,
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.7f)), shape = TileShape),
            ),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 14.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(colors)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                InputIcon(input.kind, Modifier.size(width = 34.dp, height = 26.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = input.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = if (moving) "◀  Move  ▶" else input.portName,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(fontFamily = Fonts.sans, shadow = TextShadow),
            modifier = Modifier
                .padding(top = 12.dp)
                .graphicsLayer { alpha = labelAlpha },
        )
    }
}

/** A simple line drawing of a TV (Live TV) or a plug socket (HDMI/AV). */
@Composable
private fun InputIcon(kind: InputEntry.Kind, modifier: Modifier, color: Color = Color.White) {
    androidx.compose.foundation.Canvas(modifier) {
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val white = color.copy(alpha = 0.9f)
        if (kind == InputEntry.Kind.LIVE_TV) {
            // Screen with a little stand, plus an aerial.
            val top = size.height * 0.22f
            drawRoundRect(white, Offset(0f, top), Size(size.width, size.height * 0.62f), CornerRadius(4.dp.toPx()), style = stroke)
            drawLine(white, Offset(size.width * 0.35f, size.height), Offset(size.width * 0.65f, size.height), stroke.width, StrokeCap.Round)
            drawLine(white, Offset(size.width * 0.5f, top), Offset(size.width * 0.32f, 0f), stroke.width, StrokeCap.Round)
            drawLine(white, Offset(size.width * 0.5f, top), Offset(size.width * 0.68f, 0f), stroke.width, StrokeCap.Round)
        } else if (kind == InputEntry.Kind.STORE) {
            // Shopping bag: a rounded body with a handle on top.
            val w = size.width
            val h = size.height
            val bodyTop = h * 0.32f
            drawRoundRect(
                white, Offset(w * 0.12f, bodyTop), Size(w * 0.76f, h - bodyTop),
                CornerRadius(3.dp.toPx()), style = stroke,
            )
            drawArc(
                white, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(w * 0.32f, 0f), size = Size(w * 0.36f, bodyTop * 1.6f), style = stroke,
            )
        } else if (kind == InputEntry.Kind.MIRROR) {
            // A phone with waves coming off it.
            val w = size.width
            val h = size.height
            drawRoundRect(
                white, Offset(w * 0.16f, h * 0.06f), Size(w * 0.36f, h * 0.88f),
                CornerRadius(4.dp.toPx()), style = stroke,
            )
            drawLine(white, Offset(w * 0.28f, h * 0.82f), Offset(w * 0.40f, h * 0.82f), stroke.width, StrokeCap.Round)
            for (r in listOf(0.22f, 0.4f)) {
                drawArc(
                    white, startAngle = -50f, sweepAngle = 100f, useCenter = false,
                    topLeft = Offset(w * 0.52f - w * r, h * 0.5f - w * r), size = Size(w * r * 2, w * r * 2), style = stroke,
                )
            }
        } else if (kind == InputEntry.Kind.USB) {
            // USB symbol: a stem with an arrow on top, a dot on the left branch, a square on the right.
            val cx = size.width / 2
            val h = size.height
            val sw = stroke.width
            drawLine(white, Offset(cx, h * 0.12f), Offset(cx, h * 0.84f), sw, StrokeCap.Round)
            drawPath(Path().apply {
                moveTo(cx, 0f); lineTo(cx - h * 0.12f, h * 0.16f); lineTo(cx + h * 0.12f, h * 0.16f); close()
            }, white)
            drawCircle(white, h * 0.11f, Offset(cx, h * 0.86f))
            // Left branch with a dot.
            drawLine(white, Offset(cx, h * 0.62f), Offset(cx - h * 0.32f, h * 0.44f), sw, StrokeCap.Round)
            drawLine(white, Offset(cx - h * 0.32f, h * 0.44f), Offset(cx - h * 0.32f, h * 0.34f), sw, StrokeCap.Round)
            drawCircle(white, h * 0.07f, Offset(cx - h * 0.32f, h * 0.3f))
            // Right branch with a square.
            drawLine(white, Offset(cx, h * 0.52f), Offset(cx + h * 0.32f, h * 0.36f), sw, StrokeCap.Round)
            drawLine(white, Offset(cx + h * 0.32f, h * 0.36f), Offset(cx + h * 0.32f, h * 0.26f), sw, StrokeCap.Round)
            drawRect(white, Offset(cx + h * 0.25f, h * 0.12f), Size(h * 0.14f, h * 0.14f))
        } else {
            // HDMI-style plug: wide top, narrower bottom.
            val path = Path().apply {
                moveTo(0f, size.height * 0.2f)
                lineTo(size.width, size.height * 0.2f)
                lineTo(size.width, size.height * 0.55f)
                lineTo(size.width * 0.82f, size.height * 0.85f)
                lineTo(size.width * 0.18f, size.height * 0.85f)
                lineTo(0f, size.height * 0.55f)
                close()
            }
            drawPath(path, white, style = stroke)
            drawLine(white, Offset(size.width * 0.28f, size.height * 0.45f), Offset(size.width * 0.72f, size.height * 0.45f), stroke.width, StrokeCap.Round)
        }
    }
}

/** The name shown for an Inputs-menu entry (USB Player instead of "Media Player"). */
private fun panelName(entry: GridEntry): String = when (entry) {
    is GridEntry.Input -> entry.input.label
    is GridEntry.App -> AppRepository.PANEL_NAMES[entry.app.packageName] ?: entry.app.label
    GridEntry.Junk -> "Junk"
}

/** The small picture for an Inputs-menu entry: the input's icon, or the app's own icon. */
@Composable
private fun PanelBadge(entry: GridEntry) {
    when (entry) {
        is GridEntry.Input -> InputIconBadge(entry.input.kind)
        is GridEntry.App if entry.app.packageName in SpecialTiles -> InputIconBadge(SpecialTiles.getValue(entry.app.packageName).kind)
        is GridEntry.App -> Image(
            bitmap = entry.app.icon,
            contentDescription = null,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
        )
        GridEntry.Junk -> Unit
    }
}

/**
 * Edit Inputs: every input (and USB Player) with a tick for whether it's in the Inputs menu.
 * OK ticks or unticks a row. ▶ picks it up, ▲▼ move it, OK or ◀ puts it down.
 * Every change is saved straight away.
 */
@Composable
private fun EditInputsPanel(
    candidates: List<GridEntry>,
    chosen: List<String>,
    onChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    // Ticked rows first in your order, then the rest.
    val rows = remember {
        val byKey = candidates.associateBy { it.key }
        val ticked = chosen.mapNotNull { byKey[it] }
        (ticked + candidates.filter { it.key !in chosen }).toMutableStateList()
    }
    val on = remember { chosen.toMutableStateList() }
    var carrying by remember { mutableStateOf<String?>(null) }
    val focus = remember { HashMap<String, FocusRequester>() }
    fun focusFor(key: String) = focus.getOrPut(key) { FocusRequester() }
    val scope = rememberCoroutineScope()
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }

    fun save() = onChange(rows.map { it.key }.filter { it in on })

    fun move(key: String, delta: Int) {
        val from = rows.indexOfFirst { it.key == key }
        val to = (from + delta).coerceIn(0, rows.lastIndex)
        if (from < 0 || to == from) return
        rows.add(to, rows.removeAt(from))
        save()
        scope.launch {
            withFrameNanos { }
            try { focusFor(key).requestFocus() } catch (_: IllegalStateException) { }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            AnimatedVisibility(
                visibleState = visible,
                enter = slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(320)),
            ) {
                Column(
                    modifier = Modifier
                        .width(470.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp))
                        .background(Color(0xF2121418))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp, vertical = 40.dp),
                ) {
                    Text(
                        text = "Edit Inputs",
                        color = Color.White,
                        style = TextStyle(fontFamily = Fonts.sans, fontWeight = FontWeight.Medium, fontSize = 32.sp),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                    Text(
                        text = if (carrying == null) "OK: show or hide  ·  ▶: move" else "▲▼: move  ·  OK: put down",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 16.dp),
                    )
                    rows.forEachIndexed { index, entry ->
                        key(entry.key) {
                            val ticked = entry.key in on
                            val isCarried = carrying == entry.key
                            var dropPressed by remember { mutableStateOf(false) }
                            Surface(
                                onClick = {
                                    if (carrying == null) {
                                        if (ticked) on.remove(entry.key) else on.add(entry.key)
                                        save()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .focusRequester(focusFor(entry.key))
                                    .onPreviewKeyEvent { event ->
                                        val down = event.type == KeyEventType.KeyDown
                                        if (isCarried) {
                                            when (event.key) {
                                                Key.DirectionUp -> { if (down) move(entry.key, -1); true }
                                                Key.DirectionDown -> { if (down) move(entry.key, 1); true }
                                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                                                Key.DirectionLeft, Key.Back, Key.Escape -> {
                                                    if (down) dropPressed = true
                                                    else if (dropPressed) { dropPressed = false; carrying = null }
                                                    true
                                                }
                                                Key.DirectionRight -> true
                                                else -> false
                                            }
                                        } else if (event.key == Key.DirectionRight) {
                                            if (down) carrying = entry.key
                                            true
                                        } else false
                                    },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    contentColor = Color.White,
                                    focusedContainerColor = if (isCarried) Color(0xFFDDE6FF) else Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PanelBadge(entry)
                                    Spacer(Modifier.width(16.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(text = panelName(entry), fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                        Text(
                                            text = when {
                                                isCarried -> "▲▼ to move"
                                                ticked -> "In the menu"
                                                else -> "Hidden"
                                            },
                                            fontSize = 13.sp,
                                            modifier = Modifier.graphicsLayer { alpha = 0.65f },
                                        )
                                    }
                                    // Round tick: filled green when it's in the menu.
                                    Box(
                                        Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (ticked) Color(0xFF34C759) else Color.Gray.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (ticked) Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        rows.firstOrNull()?.let {
            try { focusFor(it.key).requestFocus() } catch (_: IllegalStateException) { }
        }
    }
}

/**
 * Clear Home's own Inputs panel: a frosted panel that slides in from the right.
 * Opened with the remote's Input button. Choose what's in it with Edit Inputs in the Edit folder.
 */
@Composable
private fun InputsPanel(entries: List<GridEntry>, onPick: (GridEntry) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The dialog's own dimming is switched off below, so draw a lighter one here.
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                // Pressing Input again closes the panel.
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.TvInput) {
                        if (event.type == KeyEventType.KeyUp) onDismiss()
                        true
                    } else false
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            AnimatedVisibility(
                visibleState = visible,
                enter = slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(320)),
            ) {
                Column(
                    modifier = Modifier
                        .width(430.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp))
                        .background(Color(0xF2121418))
                        .padding(horizontal = 28.dp, vertical = 44.dp),
                ) {
                    Text(
                        text = "Inputs",
                        color = Color.White,
                        style = TextStyle(fontFamily = Fonts.sans, fontWeight = FontWeight.Medium, fontSize = 32.sp),
                        modifier = Modifier.padding(start = 12.dp, bottom = 20.dp),
                    )
                    entries.forEachIndexed { index, entry ->
                        val input = (entry as? GridEntry.Input)?.input
                        val app = (entry as? GridEntry.App)?.app
                        Surface(
                            onClick = { onPick(entry) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Color.White.copy(alpha = 0.06f),
                                contentColor = Color.White,
                                focusedContainerColor = Color.White,
                                focusedContentColor = Color.Black,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PanelBadge(entry)
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = app?.let { AppRepository.PANEL_NAMES[it.packageName] ?: it.label } ?: input!!.label,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = when {
                                            app != null -> app.label
                                            input!!.label != input.portName -> input.portName
                                            input.connected -> "Connected"
                                            else -> "Nothing plugged in"
                                        },
                                        fontSize = 13.sp,
                                        modifier = Modifier.graphicsLayer { alpha = 0.65f },
                                    )
                                }
                                if (input != null && input.connected && input.kind != InputEntry.Kind.LIVE_TV) {
                                    // Small green dot for inputs with something plugged in.
                                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(Color(0xFF34C759)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        try { first.requestFocus() } catch (_: IllegalStateException) { }
    }
}

/** The colours of an input's tile in the app grid (top-left to bottom-right). */
private fun inputColors(kind: InputEntry.Kind): List<Color> = when (kind) {
    InputEntry.Kind.LIVE_TV -> listOf(Color(0xFF3A1C71), Color(0xFF1A1033))
    InputEntry.Kind.HDMI -> listOf(Color(0xFF243B55), Color(0xFF111A26))
    InputEntry.Kind.USB -> listOf(Color(0xFF1E6B4F), Color(0xFF0E2A22))
    InputEntry.Kind.STORE -> listOf(Color(0xFF1C7CF2), Color(0xFF0B2E6B))
    InputEntry.Kind.MIRROR -> listOf(Color(0xFFE8590C), Color(0xFF4A1702))
    InputEntry.Kind.OTHER -> listOf(Color(0xFF2E3138), Color(0xFF15171C))
}

/** A mini copy of the input's grid tile (same colours and icon), for the Inputs menus. */
@Composable
private fun InputIconBadge(kind: InputEntry.Kind) {
    Box(
        Modifier
            .size(width = 72.dp, height = 41.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Brush.linearGradient(inputColors(kind))),
        contentAlignment = Alignment.Center,
    ) {
        InputIcon(kind, Modifier.size(width = 22.dp, height = 17.dp))
    }
}

/** Top-right corner of the home page: the time. */
@Composable
private fun TopCorner(modifier: Modifier) {
    val context = LocalContext.current
    val time by produceState(initialValue = "") {
        while (true) {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
            value = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
            // Wake up just after the next minute starts, rather than every second.
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
        }
    }
    Text(
        text = time,
        color = Color.White,
        style = TextStyle(
            fontFamily = Fonts.sans,
            fontWeight = FontWeight.Medium,
            fontSize = 40.sp,
            letterSpacing = 0.5.sp,
            shadow = TextShadow,
        ),
        modifier = modifier,
    )
}

/** Top-left corner of the home page: your name in script, sized to look as big as the time. */
@Composable
private fun NameTag(modifier: Modifier) {
    Text(
        text = "@Chappywashere",
        color = Color.White,
        style = TextStyle(
            fontFamily = Fonts.script,
            fontWeight = FontWeight.Bold,
            // Script letters are smaller than Google Sans at the same size, so this is a bit bigger
            // than the clock's 40 to match it by eye.
            fontSize = 46.sp,
            shadow = TextShadow,
        ),
        modifier = modifier,
    )
}

/** Small "ClearHome V1" in the bottom-right corner of the home page. */
@Composable
private fun VersionTag(modifier: Modifier) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.75f))) {
                append("ClearHome")
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.5f))) {
                append("  V1")
            }
        },
        style = TextStyle(fontFamily = Fonts.sans, fontSize = 14.sp, letterSpacing = 1.5.sp, shadow = TextShadow),
        modifier = modifier,
    )
}

/**
 * The fixed full-screen background: your own picture (see set-background.ps1), or a built-in
 * dark gradient. It darkens behind the app grid.
 */
@Composable
private fun Background(picture: ImageBitmap?, dimmed: Boolean) {
    // Everything here is drawn ONCE into a single screen-sized picture, which is then reused for every
    // frame. Redrawing several full-screen gradients each frame was too much for the TV's graphics chip.
    key(picture) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                val baked = ImageBitmap(w, h)
                CanvasDrawScope().draw(this, layoutDirection, Canvas(baked), size) {
                    if (picture != null) drawCropped(picture) else drawDefaultBackground()
                    // Slightly darker at the top for the clock, and along the bottom for the app names.
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f),
                            0.2f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.75f),
                        )
                    )
                }
                onDrawBehind { drawImage(baked) }
            }
        )
    }
    // Darkens the background behind the app grid. Not drawn at all when it's clear.
    val scrim by animateFloatAsState(if (dimmed) 0.7f else 0f, tween(FADE_MS), label = "scrim")
    if (scrim > 0f) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = scrim }.background(Color.Black))
    }
}

/**
 * Draws [picture] filling the whole area, cutting off whatever doesn't fit (like a wallpaper).
 * Taller pictures are lined up from the bottom, trimming sky rather than ground, so the horizon
 * (in a landscape photo) ends up above the row of apps instead of hidden behind it.
 */
private fun DrawScope.drawCropped(picture: ImageBitmap) {
    val scale = max(size.width / picture.width, size.height / picture.height)
    val w = (picture.width * scale).toInt()
    val h = (picture.height * scale).toInt()
    drawImage(
        image = picture,
        dstOffset = IntOffset(((size.width - w) / 2).toInt(), (size.height - h).toInt()),
        dstSize = IntSize(w, h),
        filterQuality = FilterQuality.High,
    )
}

/** Built-in background: deep night-sky blue with soft glows of colour. */
private fun DrawScope.drawDefaultBackground() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1026), Color(0xFF05060D))))
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x664B3BFF), Color.Transparent),
            center = Offset(size.width * 0.2f, size.height * 0.15f),
            radius = size.width * 0.55f,
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x4D00C2FF), Color.Transparent),
            center = Offset(size.width * 0.85f, size.height * 0.35f),
            radius = size.width * 0.5f,
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x40FF3D9A), Color.Transparent),
            center = Offset(size.width * 0.55f, size.height * 0.9f),
            radius = size.width * 0.45f,
        )
    )
}

/**
 * How far the screen scrolls to show the selected app. Android TV's own behaviour drags the selected
 * row a third of the way down the screen; this scrolls only as far as needed, with a comfortable gap.
 */
@Composable
private fun rememberCalmScroll(): BringIntoViewSpec {
    val margin = with(LocalDensity.current) { 48.dp.toPx() }
    return remember(margin) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return when {
                    // Already fully visible with room around it: don't move.
                    offset >= margin && end <= containerSize - margin -> 0f
                    // Bigger than the screen: leave it.
                    size >= containerSize - 2 * margin -> 0f
                    // Above the top edge: scroll up.
                    offset < margin -> offset - margin
                    // Below the bottom edge: scroll down.
                    else -> end - (containerSize - margin)
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    app: AppEntry,
    moving: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMove: (Int) -> Unit,
    onMoveDone: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val labelAlpha by animateFloatAsState(0f, tween(220), label = "label")

    // While moving, the tile wiggles and the left/right buttons shift it along the row.
    val wiggle = if (moving) {
        rememberInfiniteTransition(label = "wiggle")
            .animateFloat(-1.5f, 1.5f, infiniteRepeatable(tween(130), RepeatMode.Reverse), label = "wiggle")
    } else null
    val moveKeys = if (moving) {
        Modifier.onPreviewKeyEvent { event ->
            when (event.key) {
                Key.DirectionLeft, Key.DirectionRight -> {
                    if (event.type == KeyEventType.KeyDown) onMove(if (event.key == Key.DirectionLeft) -1 else 1)
                    true
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Back, Key.Escape -> {
                    if (event.type == KeyEventType.KeyUp) onMoveDone()
                    true
                }
                Key.DirectionUp, Key.DirectionDown -> true
                else -> false
            }
        }
    } else Modifier

    Column(
        // Reading the wiggle inside graphicsLayer redraws only this tile, without recomposing.
        modifier = modifier.graphicsLayer { rotationZ = wiggle?.value ?: 0f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(moveKeys)
                .onFocusChanged {
                    if (it.isFocused != isFocused) isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = app.accent,
                contentColor = Color.White,
                focusedContainerColor = app.accent,
                focusedContentColor = Color.White,
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.7f)), shape = TileShape),
            ),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 14.dp)),
        ) {
            if (app.banner != null) {
                Image(
                    bitmap = app.banner,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Phone-style app with no TV banner: show its icon on a coloured card.
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        bitmap = app.icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = app.label,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text(
            text = if (moving) "◀  Move  ▶" else app.label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(fontFamily = Fonts.sans, shadow = TextShadow),
            modifier = Modifier
                .padding(top = 12.dp)
                .graphicsLayer { alpha = if (moving) 1f else labelAlpha },
        )
    }
}

@Composable
private fun TextTile(text: String, modifier: Modifier, onClick: () -> Unit, onFocused: () -> Unit) {
    Column(modifier) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onFocusChanged { if (it.isFocused) onFocused() },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.1f),
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
        ) {
            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
        }
        // Same height as an app's name, so these line up with the app tiles.
        Spacer(Modifier.height(32.dp))
    }
}

private data class EditItem(val label: String, val kind: EditIconKind, val action: () -> Unit, val note: String? = null)

private enum class EditIconKind { SETTINGS, INPUTS, MOVE, UPDATE }

/** Simple line icons for the Clear Home Edit folder: a gear, a plug, four-way arrows. */
@Composable
private fun EditIcon(kind: EditIconKind, modifier: Modifier, color: Color = Color.White) {
    if (kind == EditIconKind.INPUTS) {
        InputIcon(InputEntry.Kind.HDMI, modifier, color)
        return
    }
    androidx.compose.foundation.Canvas(modifier) {
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = Offset(size.width / 2, size.height / 2)
        val r = minOf(size.width, size.height) / 2
        when (kind) {
            EditIconKind.SETTINGS -> {
                drawCircle(color, r * 0.55f, c, style = stroke)
                drawCircle(color, r * 0.2f, c, style = stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val dx = kotlin.math.cos(a).toFloat()
                    val dy = kotlin.math.sin(a).toFloat()
                    drawLine(color, c + Offset(dx, dy) * (r * 0.62f), c + Offset(dx, dy) * (r * 0.92f), stroke.width, StrokeCap.Round)
                }
            }
            EditIconKind.MOVE -> {
                val len = r * 0.92f
                val head = r * 0.3f
                drawLine(color, c - Offset(len, 0f), c + Offset(len, 0f), stroke.width, StrokeCap.Round)
                drawLine(color, c - Offset(0f, len), c + Offset(0f, len), stroke.width, StrokeCap.Round)
                for ((tip, back) in listOf(
                    Offset(len, 0f) to Offset(-1f, 0f), Offset(-len, 0f) to Offset(1f, 0f),
                    Offset(0f, len) to Offset(0f, -1f), Offset(0f, -len) to Offset(0f, 1f),
                )) {
                    val side = Offset(back.y, back.x)
                    drawLine(color, c + tip, c + tip + back * head + side * head, stroke.width, StrokeCap.Round)
                    drawLine(color, c + tip, c + tip + back * head - side * head, stroke.width, StrokeCap.Round)
                }
            }
            EditIconKind.UPDATE -> {
                // A down arrow into a tray.
                val top = c.y - r * 0.85f
                val tip = c.y + r * 0.35f
                drawLine(color, Offset(c.x, top), Offset(c.x, tip), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(c.x, tip), Offset(c.x - r * 0.38f, tip - r * 0.38f), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(c.x, tip), Offset(c.x + r * 0.38f, tip - r * 0.38f), stroke.width, StrokeCap.Round)
                val tray = Path().apply {
                    moveTo(c.x - r * 0.85f, c.y + r * 0.3f)
                    lineTo(c.x - r * 0.85f, c.y + r * 0.85f)
                    lineTo(c.x + r * 0.85f, c.y + r * 0.85f)
                    lineTo(c.x + r * 0.85f, c.y + r * 0.3f)
                }
                drawPath(tray, color, style = stroke)
            }
            EditIconKind.INPUTS -> Unit
        }
    }
}

/** The folder at the bottom of the grid: three mini icons, like a folder of apps. */
@Composable
private fun EditFolderTile(modifier: Modifier, onClick: () -> Unit, onFocused: () -> Unit, updateReady: Boolean = false) {
    var isFocused by remember { mutableStateOf(false) }
    val labelAlpha by animateFloatAsState(0f, tween(220), label = "label")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onFocusChanged {
                    if (it.isFocused != isFocused) isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
                focusedContainerColor = Color.White.copy(alpha = 0.26f),
                focusedContentColor = Color.White,
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.7f)), shape = TileShape),
            ),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 14.dp)),
        ) {
            // App-style banner: a colour gradient with a sliders icon and the name.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(Color(0xFF5B4BDB), Color(0xFF1E8C95)))),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
                    val w = 2.6.dp.toPx()
                    val knob = 4.5.dp.toPx()
                    listOf(0.22f to 0.32f, 0.5f to 0.7f, 0.78f to 0.45f).forEach { (y, x) ->
                        val yy = size.height * y
                        drawLine(Color.White.copy(alpha = 0.85f), Offset(0f, yy), Offset(size.width, yy), w, StrokeCap.Round)
                        drawCircle(Color.White, knob, Offset(size.width * x, yy))
                    }
                }
                Column {
                    Text("CLEAR HOME", fontSize = 10.sp, letterSpacing = 1.5.sp, color = Color.White.copy(alpha = 0.8f))
                    Text("Edit", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
            // A small "Update" badge when a new version of Clear Home is waiting.
            if (updateReady) {
                Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.TopStart) {
                    Text(
                        "UPDATE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFE5484D))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Text(
            text = "Clear Home Edit",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(fontFamily = Fonts.sans, shadow = TextShadow),
            modifier = Modifier
                .padding(top = 12.dp)
                .graphicsLayer { alpha = labelAlpha },
        )
    }
}

/**
 * The opened folder: a frosted box that pops up in the middle with "Clear Home Edit" in its
 * top-left corner and Settings, All Inputs and Move Apps inside.
 */
@Composable
private fun EditMenu(
    arranging: Boolean,
    hasInputs: Boolean,
    onSettings: () -> Unit,
    onInputs: () -> Unit,
    onMoveApps: () -> Unit,
    update: Updater.State,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val updateLabel = when (update) {
        is Updater.State.Available -> "Install Update"
        is Updater.State.Installing -> "Install Update"
        else -> "Check for Updates"
    }
    val updateNote = when (update) {
        Updater.State.Idle -> "Version ${BuildConfig.VERSION_NAME}"
        Updater.State.Checking -> "Checking…"
        Updater.State.UpToDate -> "Up to date"
        Updater.State.NotSetUp -> "Not set up yet"
        is Updater.State.Available -> "New version ready"
        is Updater.State.Downloading -> "Downloading ${update.percent}%"
        Updater.State.Installing -> "Confirm on screen"
        is Updater.State.Failed -> update.message
    }
    val items = buildList {
        add(EditItem("Settings", EditIconKind.SETTINGS, onSettings))
        if (hasInputs) add(EditItem("Edit Inputs", EditIconKind.INPUTS, onInputs))
        add(EditItem(if (arranging) "Done Moving" else "Move Apps", EditIconKind.MOVE, onMoveApps))
        add(EditItem(updateLabel, EditIconKind.UPDATE, onUpdate, updateNote))
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = visible,
                enter = scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.8f) + fadeIn(tween(200)),
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(34.dp))
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFA3A3A40), Color(0xFA1C1C20)))
                        )
                        .padding(start = 36.dp, end = 36.dp, top = 28.dp, bottom = 36.dp),
                ) {
                    Text(
                        text = "Clear Home Edit",
                        color = Color.White,
                        style = TextStyle(fontFamily = Fonts.sans, fontWeight = FontWeight.Medium, fontSize = 26.sp),
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        items.forEachIndexed { index, (label, kind, action, note) ->
                            var focused by remember { mutableStateOf(false) }
                            Surface(
                                onClick = action,
                                modifier = Modifier
                                    .size(width = 190.dp, height = 150.dp)
                                    .onFocusChanged { focused = it.isFocused }
                                    .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    contentColor = Color.White,
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    EditIcon(kind, Modifier.size(40.dp), if (focused) Color.Black else Color.White)
                                    Spacer(Modifier.height(14.dp))
                                    Text(text = label, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                    if (note != null) {
                                        Text(
                                            text = note,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            modifier = Modifier.padding(top = 4.dp).graphicsLayer { alpha = 0.65f },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        try { first.requestFocus() } catch (_: IllegalStateException) { }
    }
}

/** Frosted pop-up shown when you hold OK on an app. */
@Composable
private fun AppMenu(title: String, options: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    // The menu opens while OK is still held down. Ignore OK until it has been pressed afresh, so
    // letting go of that hold doesn't pick the first option.
    var freshPress by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .onPreviewKeyEvent { event ->
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) freshPress = true
                            !freshPress
                        }
                        else -> false
                    }
                }
                .width(380.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xF22C2C2E))
                .padding(20.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
            )
            options.forEachIndexed { index, (label, action) ->
                Surface(
                    onClick = {
                        onDismiss()
                        action()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Color.Black,
                    ),
                ) {
                    Text(
                        text = label,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        try { first.requestFocus() } catch (_: IllegalStateException) { }
    }
}

/**
 * The screensaver (PictureDream): the home page without the apps — your picture, your name,
 * the time and "ClearHome V1", in exactly the same places.
 */
@Composable
fun ScreensaverScreen(picture: ImageBitmap?) {
    Box(Modifier.fillMaxSize()) {
        Background(picture, dimmed = false)
        NameTag(Modifier.align(Alignment.TopStart).padding(top = 30.dp, start = EdgePadding))
        TopCorner(Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = EdgePadding))
        VersionTag(Modifier.align(Alignment.BottomEnd).padding(end = EdgePadding, bottom = 22.dp))
    }
}
