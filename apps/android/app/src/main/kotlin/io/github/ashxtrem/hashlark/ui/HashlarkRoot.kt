// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ashxtrem.hashlark.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ashxtrem.hashlark.core.AddSource
import io.github.ashxtrem.hashlark.system.LanController
import io.github.ashxtrem.hashlark.ui.downloads.AddTorrentFlow
import io.github.ashxtrem.hashlark.ui.downloads.DownloadsScreen
import io.github.ashxtrem.hashlark.ui.downloads.DownloadsViewModel
import io.github.ashxtrem.hashlark.ui.library.LibraryTabs
import io.github.ashxtrem.hashlark.ui.lan.SendToDeviceSheet
import io.github.ashxtrem.hashlark.ui.common.CenteredMessage
import io.github.ashxtrem.hashlark.ui.common.DetailChrome
import io.github.ashxtrem.hashlark.ui.common.LocalDetailChrome
import io.github.ashxtrem.hashlark.ui.common.LoadingBox
import io.github.ashxtrem.hashlark.ui.library.FavoritesScreen
import io.github.ashxtrem.hashlark.ui.library.HistoryScreen
import io.github.ashxtrem.hashlark.ui.providers.AddProviderDialog
import io.github.ashxtrem.hashlark.ui.providers.ProvidersScreen
import io.github.ashxtrem.hashlark.ui.providers.ProvidersViewModel
import io.github.ashxtrem.hashlark.ui.providers.ReposViewModel
import io.github.ashxtrem.hashlark.ui.providers.TrustDialog
import io.github.ashxtrem.hashlark.ui.search.SearchScreen
import io.github.ashxtrem.hashlark.ui.search.SearchViewModel
import io.github.ashxtrem.hashlark.ui.settings.SettingsScreen
import io.github.ashxtrem.hashlark.ui.settings.SettingsViewModel
import io.github.ashxtrem.hashlark.ui.theme.LocalNavColors

/** Everything the root needs; the activity creates these once and they survive rotation and folding. */
class Screens(
    val app: AppViewModel,
    val search: SearchViewModel,
    val library: LibraryViewModel,
    val providers: ProvidersViewModel,
    val repos: ReposViewModel,
    val settings: SettingsViewModel,
    val downloads: DownloadsViewModel,
    /** LAN sharing; `null` in tests that render the UI without the app's process state. */
    val lan: LanController? = null,
)

/**
 * The app's frame: the navigation (bottom bar below 600 dp, a compact rail up to 1199 dp, a sidebar
 * from 1200 dp, none in tabletop posture or while a detail is full-screen), the current screen, and the
 * dialogs and messages that belong to no single screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HashlarkRoot(screens: Screens, pendingDefinition: PendingDefinition?, onDefinitionHandled: () -> Unit) {
    val app = screens.app
    val shape = rememberWindowShape()
    var destination by rememberSaveable { mutableStateOf(Destination.Search) }
    val snackbar = remember { SnackbarHostState() }
    val searchFocus = remember { FocusRequester() }
    val saveable = rememberSaveableStateHolder()
    val startError by app.startError.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val update by app.visibleUpdate.collectAsStateWithLifecycle()
    val trustPreview by screens.repos.preview.collectAsStateWithLifecycle()

    val actions = rememberResultActions(app) {
        // A browser check finished: the provider may work now, so search again.
        app.refreshProviders()
        if (screens.search.state.value.shown != null) screens.search.run()
    }
    val lan = screens.lan

    // Links a paired computer sends while Hashlark is open go straight to the torrent client.
    LaunchedEffect(lan) {
        lan?.received?.collect(actions::openReceived)
    }
    // A computer paired with this phone (Settings → Show pairing PIN).
    LaunchedEffect(lan) {
        lan?.paired?.collect { app.say("Paired with ${it.name}") }
    }

    LaunchedEffect(Unit) {
        app.events.collect { event ->
            when (event) {
                is AppEvent.Navigate -> destination = event.destination
                is AppEvent.RunSearch -> {
                    destination = Destination.Search
                    screens.search.run(event.query)
                }
                is AppEvent.ImportSites -> {
                    destination = Destination.Providers
                    screens.providers.setup.value = event.link
                }
                is AppEvent.ImportRepo -> {
                    destination = Destination.Providers
                    screens.providers.setup.value = io.github.ashxtrem.hashlark.ui.providers.setupLink("repo", event.url, event.ids)
                }
                is AppEvent.ImportDefinition -> Unit // shown by the activity through pendingDefinition
                is AppEvent.AddTorrent -> app.requestAdd(event.source)
            }
        }
    }
    LaunchedEffect(Unit) {
        app.messages.collect { message ->
            val result = snackbar.showSnackbar(message.text, message.actionLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) message.onAction?.invoke()
        }
    }

    BackHandler(enabled = destination != Destination.Search) { destination = Destination.Search }

    // The "In downloads" badges on results follow the client whenever a list of results is opened.
    val clientOn = settings?.torrents?.enabled == true
    LaunchedEffect(destination, clientOn) {
        if (clientOn && (destination == Destination.Search || destination == Destination.Favorites)) app.refreshTorrentIds()
    }

    val imeVisible = WindowInsets.isImeVisible
    val chrome = remember { DetailChrome() }
    val nav = LocalNavColors.current
    // The window decides which navigation there is; a full-screen detail hides it (Back returns to the list).
    val layoutType = when {
        chrome.fullScreen -> NavigationSuiteType.None
        shape.navigation == NavKind.Rail -> NavigationSuiteType.NavigationRail
        // A bottom bar would sit on top of the keyboard and eat the little room left.
        shape.navigation == NavKind.Bar -> if (imeVisible) NavigationSuiteType.None else NavigationSuiteType.NavigationBar
        else -> NavigationSuiteType.None
    }
    val drawerShown = shape.navigation == NavKind.Drawer && !chrome.fullScreen
    val barShown = layoutType == NavigationSuiteType.NavigationBar
    // The bottom bar looks after the bottom inset itself; every other layout needs it here.
    val sides = WindowInsetsSides.Top + WindowInsetsSides.Horizontal
    val insets = WindowInsets.safeDrawing.only(if (barShown) sides else sides + WindowInsetsSides.Bottom)
    // A rail or sidebar already sits inside the start inset.
    // Five labels fit only with normal-sized text on a window that is not tiny; otherwise the icons carry the names.
    val labelsAlways = shape.fontScale <= 1.3f && shape.widthDp >= 340.dp
    val startTaken = layoutType == NavigationSuiteType.NavigationRail || drawerShown

    val itemColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = nav.onIndicator,
            selectedTextColor = nav.content,
            indicatorColor = nav.indicator,
            unselectedIconColor = nav.content,
            unselectedTextColor = nav.content,
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = nav.onIndicator,
            selectedTextColor = nav.content,
            indicatorColor = nav.indicator,
            unselectedIconColor = nav.content,
            unselectedTextColor = nav.content,
        ),
    )

    Row(Modifier.fillMaxSize()) {
        if (drawerShown) {
            PermanentDrawerSheet(
                Modifier.width(WindowShape.DRAWER_WIDTH),
                drawerContainerColor = nav.container,
                drawerContentColor = nav.content,
            ) {
                Text(
                    "Hashlark",
                    style = MaterialTheme.typography.titleLarge,
                    color = nav.indicator,
                    modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 16.dp),
                )
                Destination.shownIn(NavKind.Drawer).forEach { item ->
                    NavigationDrawerItem(
                        label = { Text(item.label) },
                        selected = item == destination,
                        onClick = { destination = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = nav.indicator,
                            selectedIconColor = nav.onIndicator,
                            selectedTextColor = nav.onIndicator,
                            unselectedContainerColor = Color.Transparent,
                            unselectedIconColor = nav.content,
                            unselectedTextColor = nav.content,
                        ),
                    )
                }
            }
        }
        NavigationSuiteScaffold(
            layoutType = layoutType,
            modifier = Modifier.weight(1f),
            navigationSuiteColors = NavigationSuiteDefaults.colors(
                navigationBarContainerColor = nav.container,
                navigationBarContentColor = nav.content,
                navigationRailContainerColor = nav.container,
                navigationRailContentColor = nav.content,
            ),
            navigationSuiteItems = {
                // A bottom bar has five items: History is a tab of Favourites there.
                val highlighted = Destination.highlighted(destination, shape.navigation)
                Destination.shownIn(shape.navigation).forEach { item ->
                    item(
                        selected = item == highlighted,
                        onClick = { destination = item },
                        // Without labels the icon carries the destination name for screen readers.
                        icon = { Icon(item.icon, contentDescription = if (labelsAlways) null else item.label) },
                        label = if (labelsAlways) {
                            { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        } else {
                            null
                        },
                        alwaysShowLabel = labelsAlways,
                        colors = itemColors,
                    )
                }
            },
        ) {
            Box(
                Modifier.fillMaxSize().then(
                    if (startTaken) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier,
                ),
            ) {
                Column(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
                    update?.let { available ->
                        UpdateBanner(
                            version = available.version,
                            onView = { actions.viewOnSite(available.pageUrl) },
                            onDismiss = app::dismissUpdate,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            startError != null -> CenteredMessage(
                                "Hashlark could not start",
                                body = startError,
                                action = { Button(onClick = app::retryStart) { Text("Try again") } },
                            )
                            settings == null -> LoadingBox(label = "Starting…")
                            else -> CompositionLocalProvider(LocalDetailChrome provides chrome) {
                                saveable.SaveableStateProvider(destination.name) {
                                    Screen(destination, shape, screens, actions, searchFocus) { destination = it }
                                }
                            }
                        }
                    }
                }
                SnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(8.dp),
                )
            }
        }
    }

    // ----- dialogs that belong to no screen ---------------------------------------------------------------

    if (settings?.ui?.firstRunDone == false) {
        WelcomeDialog { app.updateSettings { it.copy(ui = it.ui.copy(firstRunDone = true)) } }
    }
    // An add that came while the built-in client is off: a magnet gets the No torrent client dialog below.
    val clientOffPrompt by app.clientOffPrompt.collectAsStateWithLifecycle()
    LaunchedEffect(clientOffPrompt) {
        val prompt = clientOffPrompt ?: return@LaunchedEffect
        val source = prompt.source
        if (source is AddSource.Magnet) {
            actions.noHandlerMagnet = source.uri
            app.dismissClientOffPrompt()
        }
    }
    clientOffPrompt?.takeIf { it.source !is AddSource.Magnet }?.let { prompt ->
        TurnOnClientDialog(
            onTurnOn = {
                app.dismissClientOffPrompt()
                app.turnOnBuiltInClient(retry = prompt.source, title = prompt.title)
            },
            onDismiss = app::dismissClientOffPrompt,
        )
    }
    actions.noHandlerMagnet?.let { magnet ->
        NoHandlerDialog(
            onTurnOn = if (clientOn) {
                null
            } else {
                {
                    actions.noHandlerMagnet = null
                    app.turnOnBuiltInClient(retry = AddSource.Magnet(magnet))
                }
            },
            onCopy = {
                actions.copyText("Magnet link", magnet)
                app.say("Magnet link copied")
                actions.noHandlerMagnet = null
            },
            onShare = {
                actions.shareText("Magnet link", magnet)
                actions.noHandlerMagnet = null
            },
            onDismiss = { actions.noHandlerMagnet = null },
        )
    }
    actions.chooseClient?.let { result ->
        val context = androidx.compose.ui.platform.LocalContext.current
        val handlers = remember { io.github.ashxtrem.hashlark.system.MagnetLauncher.handlers(context) }
        fun choose(id: String) {
            actions.chooseClient = null
            actions.open(result, choice = id)
        }
        AlertDialog(
            onDismissRequest = { actions.chooseClient = null },
            title = { Text("Download with") },
            text = { androidx.compose.foundation.lazy.LazyColumn {
                item { TextButton(onClick = { choose("builtin") }) { Text("Hashlark") } }
                items(handlers.size) { i -> TextButton(onClick = { choose(handlers[i].packageName) }) { Text(handlers[i].label) } }
                if (lan != null) item { TextButton(onClick = { choose("device") }) { Text("Paired device") } }
            } },
            confirmButton = { TextButton(onClick = { actions.chooseClient = null }) { Text("Cancel") } },
        )
    }
    val sendTarget = actions.sendTarget
    if (sendTarget != null && lan != null) {
        SendToDeviceSheet(sendTarget, lan, say = { app.say(it) }, onDismiss = { actions.sendTarget = null })
    }
    // The one-time notice, the Add sheet and the permission prompts of every add.
    AddTorrentFlow(app)
    trustPreview?.let { TrustDialog(it, screens.repos.suggestions, onTrust = { ids -> screens.repos.confirmAdd(ids, screens.providers) }, onDismiss = screens.repos::cancelAdd) }
    pendingDefinition?.let { pending ->
        AddProviderDialog(
            vm = screens.providers,
            initialYaml = pending.yaml,
            onDismiss = onDefinitionHandled,
            onAdded = { destination = Destination.Providers },
        )
    }
}

/** A provider definition that arrived from another app and awaits confirmation. */
data class PendingDefinition(val yaml: String, val fileName: String?)

@Composable
private fun Screen(
    destination: Destination,
    shape: WindowShape,
    screens: Screens,
    actions: ResultActions,
    searchFocus: FocusRequester,
    navigate: (Destination) -> Unit,
) {
    val modifier = Modifier.fillMaxSize()
    // On a bottom-bar layout Favourites and History share one screen with a tab row.
    val tabs: (@Composable (history: Boolean) -> Unit)? = if (Destination.libraryTabs(shape.navigation)) {
        { history -> LibraryTabs(history) { navigate(if (it) Destination.History else Destination.Favorites) } }
    } else {
        null
    }
    when (destination) {
        Destination.Search -> SearchScreen(shape, screens.app, screens.search, screens.library, actions, searchFocus, modifier)
        Destination.Downloads -> DownloadsScreen(screens.app, screens.downloads, modifier)
        Destination.Favorites -> FavoritesScreen(screens.app, screens.library, actions, modifier, tabs = tabs?.let { { it(false) } })
        Destination.History -> HistoryScreen(screens.library, onRun = { query ->
            screens.app.post(AppEvent.RunSearch(query))
        }, modifier = modifier, tabs = tabs?.let { { it(true) } })
        Destination.Providers -> ProvidersScreen(screens.app, screens.providers, screens.repos, actions, modifier)
        Destination.Settings -> SettingsScreen(screens.app, screens.settings, modifier)
    }
}

@Composable
private fun UpdateBanner(version: String, onView: () -> Unit, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Version $version is available", Modifier.weight(1f))
            TextButton(onClick = onView) { Text("View release") }
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Dismiss") }
        }
    }
}

@Composable
private fun WelcomeDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Welcome to Hashlark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hashlark searches many torrent indexers at once and hands what you pick to your torrent client.")
                Text("• It starts with legal sources only, such as the Internet Archive. You can add more sites under Search sites.")
                Text("• Hashlark hosts no content and doesn't download anything itself.")
                Text(
                    "• No telemetry. Hashlark only contacts the providers you enable, definition repositories you add, " +
                        "and GitHub to check for updates (you can turn this off).",
                )
                Text(
                    "You are responsible for complying with the law and copyright where you live.",
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        },
        confirmButton = { Button(onClick = onAccept) { Text("I understand, get started") } },
    )
}

@Composable
private fun TurnOnClientDialog(onTurnOn: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("The built-in client is off") },
        text = { Text("Hashlark needs its built-in client to download this torrent. Turn it on and add the torrent?") },
        confirmButton = { Button(onClick = onTurnOn) { Text("Turn on the built-in client") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NoHandlerDialog(onTurnOn: (() -> Unit)?, onCopy: () -> Unit, onShare: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("No torrent client found") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (onTurnOn != null) {
                        "No app on this device opens magnet links. Hashlark can download it with its built-in client, " +
                            "or you can copy or share the link to use it elsewhere."
                    } else {
                        "No app on this device opens magnet links. Install a torrent client, or copy or share the link to use it elsewhere."
                    },
                )
                if (onTurnOn != null) {
                    Button(onClick = onTurnOn, modifier = Modifier.fillMaxWidth()) { Text("Turn on the built-in client") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCopy) { Text("Copy magnet") } },
        dismissButton = {
            Row {
                TextButton(onClick = onShare) { Text("Share") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}
