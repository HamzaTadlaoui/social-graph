package io.github.hamzatadlaoui.socialgraph.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.hamzatadlaoui.socialgraph.AppContainer
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.contacts.PhoneContacts
import io.github.hamzatadlaoui.socialgraph.ui.contacts.ContactSuggestionsScreen
import io.github.hamzatadlaoui.socialgraph.ui.contacts.ContactSuggestionsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.documents.DocumentScreen
import io.github.hamzatadlaoui.socialgraph.ui.documents.DocumentViewModel
import io.github.hamzatadlaoui.socialgraph.ui.documents.DocumentsScreen
import io.github.hamzatadlaoui.socialgraph.ui.documents.DocumentsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.events.EventScreen
import io.github.hamzatadlaoui.socialgraph.ui.events.EventViewModel
import io.github.hamzatadlaoui.socialgraph.ui.events.EventsScreen
import io.github.hamzatadlaoui.socialgraph.ui.events.EventsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.family.FamilyScreen
import io.github.hamzatadlaoui.socialgraph.ui.family.FamilyViewModel
import io.github.hamzatadlaoui.socialgraph.ui.gaps.GapsScreen
import io.github.hamzatadlaoui.socialgraph.ui.gaps.GapsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.graph.GraphScreen
import io.github.hamzatadlaoui.socialgraph.ui.graph.GraphViewModel
import io.github.hamzatadlaoui.socialgraph.ui.people.GendersScreen
import io.github.hamzatadlaoui.socialgraph.ui.people.GendersViewModel
import io.github.hamzatadlaoui.socialgraph.ui.people.PeopleListScreen
import io.github.hamzatadlaoui.socialgraph.ui.people.PeopleViewModel
import io.github.hamzatadlaoui.socialgraph.ui.people.PersonEditScreen
import io.github.hamzatadlaoui.socialgraph.ui.people.PersonEditViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.AddRelationshipScreen
import io.github.hamzatadlaoui.socialgraph.ui.person.AddRelationshipViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.PersonProfileScreen
import io.github.hamzatadlaoui.socialgraph.ui.person.PersonProfileViewModel
import io.github.hamzatadlaoui.socialgraph.ui.settings.SettingsScreen
import io.github.hamzatadlaoui.socialgraph.ui.settings.SettingsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.share.ReceiveScreen
import io.github.hamzatadlaoui.socialgraph.ui.share.ReceiveViewModel
import io.github.hamzatadlaoui.socialgraph.ui.share.SendScreen
import io.github.hamzatadlaoui.socialgraph.ui.share.SendViewModel
import io.github.hamzatadlaoui.socialgraph.ui.theme.Condensed
import io.github.hamzatadlaoui.socialgraph.ui.timeline.TimelineScreen
import io.github.hamzatadlaoui.socialgraph.ui.timeline.TimelineViewModel

private object Routes {
    const val PEOPLE = "people"
    const val GRAPH = "graph"
    const val FAMILY = "family"
    const val FILES = "files"
    const val EVENTS = "events"
    const val EVENT = "event"
    const val DOCUMENT = "document"
    const val EDIT = "edit"
    const val PROFILE = "person"
    const val ADD_TIE = "tie"
    const val SETTINGS = "settings"
    const val GENDERS = "genders"
    const val CONTACTS = "contacts"
    const val TIMELINE = "timeline"
    const val GAPS = "gaps"
    const val SEND = "send"
    const val RECEIVE = "receive"
    const val ID = "id"
    const val NAME = "name"

    /** No id means a new person, who may already have a [name] - the one just looked for and not found. */
    fun edit(personId: String? = null, name: String = "") = "$EDIT?$ID=${personId.orEmpty()}&$NAME=${Uri.encode(name)}"

    fun profile(personId: String) = "$PROFILE/$personId"

    fun addTie(personId: String) = "$ADD_TIE/$personId"

    fun document(documentId: String) = "$DOCUMENT/$documentId"

    fun event(eventId: String) = "$EVENT/$eventId"

    /** No person means everyone's. */
    fun timeline(personId: String? = null) = "$TIMELINE?$ID=${personId.orEmpty()}"

    /** No person means whoever the network is showing; see [LookingAt]. */
    fun send(personId: String? = null) = "$SEND?$ID=${personId.orEmpty()}"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.PEOPLE, R.string.tab_people, Icons.Default.Group),
    Tab(Routes.GRAPH, R.string.tab_graph, Icons.Default.Hub),
    Tab(Routes.FAMILY, R.string.tab_family, Icons.Default.AccountTree),
    Tab(Routes.EVENTS, R.string.tab_calendar, Icons.Default.CalendarMonth),
    Tab(Routes.FILES, R.string.tab_files, Icons.Default.Folder),
)

@Composable
fun SocialGraphApp(container: AppContainer, incoming: Uri?, onIncomingTaken: () -> Unit) {
    // Read from resources rather than decided here: true where the app speaks
    // Arabic, so names come out in Arabic script wherever people have them.
    CompositionLocalProvider(LocalArabicNames provides booleanResource(R.bool.prefer_arabic_names)) {
        AppNavigation(container, incoming, onIncomingTaken)
    }
}

@Composable
private fun AppNavigation(container: AppContainer, incoming: Uri?, onIncomingTaken: () -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = route in tabs.map { it.route }

    // A file opened from another app: looked at first, whatever was on screen.
    LaunchedEffect(incoming, entry != null) {
        if (incoming == null || entry == null) return@LaunchedEffect
        container.lookingAt.file = LookingAt.Waiting(incoming, fetched = false)
        onIncomingTaken()
        navController.navigate(Routes.RECEIVE) { popUpTo(Routes.RECEIVE) { inclusive = true } }
    }

    Scaffold(
        // Each screen keeps its own distance from the edges of the phone. Done
        // here as well, it was done twice, and every title had an empty band
        // above it.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            Column {
                NoticeBar(container.notices, modifier = if (onTab) Modifier else Modifier.navigationBarsPadding())
                // The bar is for the ways of looking at the same database; a form
                // opened on top of one of them is not one more place to be.
                if (onTab) TabBar(route) { navController.switchTo(it) }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.PEOPLE,
            // Said to be used up, so that a screen does not leave room for the
            // phone's own buttons twice - nor for them under the keyboard.
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
        ) {
            composable(Routes.PEOPLE) {
                PeopleListScreen(
                    viewModel = viewModel { PeopleViewModel(container.repository, container.backups, container.desk) },
                    photos = container.photos,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onAddPerson = { name -> navController.go(Routes.edit(name = name)) },
                    onAddFamilyOf = { navController.go(Routes.addTie(it)) },
                    onOpenContacts = { navController.go(Routes.CONTACTS) },
                    onOpenSettings = { navController.go(Routes.SETTINGS) },
                    onOpenFile = { navController.look(it, container) },
                )
            }

            composable(Routes.CONTACTS) {
                val context = LocalContext.current.applicationContext
                ContactSuggestionsScreen(
                    viewModel = viewModel {
                        ContactSuggestionsViewModel(
                            repository = container.repository,
                            photos = container.photos,
                            readContacts = { PhoneContacts.read(context.contentResolver) },
                            remembered = PhoneContacts.Remembered(context),
                        )
                    },
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onBack = navController::back,
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel { SettingsViewModel(container) },
                    onOpenGenders = { navController.go(Routes.GENDERS) },
                    onOpenFile = { navController.look(it, container) },
                    onBack = navController::back,
                )
            }

            composable(Routes.TIMELINE.withOptional(Routes.ID), listOf(optional(Routes.ID))) { at ->
                TimelineScreen(
                    viewModel = viewModel { TimelineViewModel(container.repository, at.text(Routes.ID).ifEmpty { null }) },
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onOpenEvent = { navController.go(Routes.event(it)) },
                    onBack = navController::back,
                )
            }

            composable(Routes.GAPS) {
                GapsScreen(
                    viewModel = viewModel { GapsViewModel(container.repository, container.dismissed, container.notices, container.trash) },
                    photos = container.photos,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onBack = navController::back,
                )
            }

            composable(Routes.GENDERS) {
                GendersScreen(
                    viewModel = viewModel { GendersViewModel(container.repository) },
                    photos = container.photos,
                    onBack = navController::back,
                )
            }

            composable(Routes.GRAPH) {
                GraphScreen(
                    viewModel = viewModel { GraphViewModel(container.repository, container.lookingAt) },
                    photos = container.photos,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onSend = { navController.go(Routes.send()) },
                )
            }

            composable(Routes.FAMILY) {
                FamilyScreen(
                    viewModel = viewModel { FamilyViewModel(container.repository, container.lookingAt) },
                    photos = container.photos,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onSend = { navController.go(Routes.send(it)) },
                )
            }

            composable(Routes.FILES) {
                DocumentsScreen(
                    viewModel = viewModel { DocumentsViewModel(container.repository, container.documents) },
                    files = container.documents,
                    onOpenDocument = { navController.go(Routes.document(it)) },
                )
            }

            composable(Routes.DOCUMENT.withId(), listOf(id())) { at ->
                DocumentScreen(
                    viewModel = viewModel {
                        DocumentViewModel(container.repository, container.documents, container.photos, at.text(Routes.ID), container.remover)
                    },
                    files = container.documents,
                    photos = container.photos,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onOpenEvent = { navController.go(Routes.event(it)) },
                    onDeleted = navController::back,
                    onBack = navController::back,
                )
            }

            composable(Routes.EVENTS) {
                EventsScreen(
                    viewModel = viewModel { EventsViewModel(container.repository, container.dismissed) },
                    photos = container.photos,
                    onOpenEvent = { navController.go(Routes.event(it)) },
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onOpenTimeline = { navController.go(Routes.timeline()) },
                    onOpenGaps = { navController.go(Routes.GAPS) },
                )
            }

            composable(Routes.EVENT.withId(), listOf(id())) { at ->
                EventScreen(
                    viewModel = viewModel {
                        EventViewModel(
                            container.repository, at.text(Routes.ID), container.photos, container.documents, container.scope, container.remover,
                        )
                    },
                    photos = container.photos,
                    files = container.documents,
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onOpenDocument = { navController.go(Routes.document(it)) },
                    onDeleted = navController::back,
                    onBack = navController::back,
                )
            }

            composable(Routes.EDIT.withOptional(Routes.ID, Routes.NAME), listOf(optional(Routes.ID), optional(Routes.NAME))) { at ->
                val personId = at.text(Routes.ID).ifEmpty { null }
                PersonEditScreen(
                    viewModel = viewModel {
                        PersonEditViewModel(
                            container.repository, container.photos, personId, createSavedStateHandle(), container.remover, at.text(Routes.NAME),
                        )
                    },
                    photos = container.photos,
                    onSaved = { savedId ->
                        navController.popBackStack()
                        // A person just created opens straight into their page.
                        if (personId == null) navController.navigate(Routes.profile(savedId))
                    },
                    // Their page went with them, so do not land back on it.
                    onDeleted = { navController.popBackStack(Routes.PEOPLE, inclusive = false) },
                    onBack = navController::back,
                )
            }

            composable(Routes.PROFILE.withId(), listOf(id())) { at ->
                val personId = at.text(Routes.ID)
                // Only needed for its createDraft - the profile's own "Add
                // event" button starts an event the same way the Events
                // tab's own button does, just with this person marked present
                // from the start.
                val eventsViewModel: EventsViewModel = viewModel { EventsViewModel(container.repository, container.dismissed) }
                PersonProfileScreen(
                    viewModel = viewModel {
                        PersonProfileViewModel(
                            container.repository, personId, container.photos, container.documents, container.remover, createSavedStateHandle(),
                        )
                    },
                    photos = container.photos,
                    files = container.documents,
                    onOpenDocument = { navController.go(Routes.document(it)) },
                    onEdit = { navController.go(Routes.edit(personId)) },
                    onOpenTimeline = { navController.go(Routes.timeline(personId)) },
                    onAddRelationship = { navController.go(Routes.addTie(personId)) },
                    // Walking to a neighbour keeps the trail, so Back retraces it.
                    onOpenPerson = { navController.go(Routes.profile(it)) },
                    onOpenEvent = { navController.go(Routes.event(it)) },
                    onAddEvent = { eventsViewModel.createDraft(attendeeId = personId) { navController.go(Routes.event(it.id)) } },
                    onShowInGraph = {
                        container.lookingAt.centre.value = personId
                        navController.switchTo(Routes.GRAPH, keepPlace = false)
                    },
                    onShowInTree = {
                        container.lookingAt.centre.value = personId
                        navController.switchTo(Routes.FAMILY, keepPlace = false)
                    },
                    onSend = { navController.go(Routes.send(personId)) },
                    onBack = navController::back,
                )
            }

            composable(Routes.ADD_TIE.withId(), listOf(id())) { at ->
                AddRelationshipScreen(
                    viewModel = viewModel { AddRelationshipViewModel(container.repository, at.text(Routes.ID), container.notices) },
                    photos = container.photos,
                    onBack = navController::back,
                )
            }

            composable(Routes.SEND.withOptional(Routes.ID), listOf(optional(Routes.ID))) { at ->
                SendScreen(
                    viewModel = viewModel {
                        SendViewModel(container.repository, container.desk, at.text(Routes.ID).ifEmpty { null }, container.lookingAt.shown)
                    },
                    desk = container.desk,
                    notices = container.notices,
                    photos = container.photos,
                    onBack = navController::back,
                )
            }

            composable(Routes.RECEIVE) {
                ReceiveScreen(
                    viewModel = viewModel { ReceiveViewModel(container.repository, container.desk, container.lookingAt.file) },
                    photos = container.photos,
                    onOpenPerson = { id ->
                        navController.popBackStack(Routes.PEOPLE, inclusive = false)
                        navController.navigate(Routes.profile(id))
                    },
                    onDone = { navController.popBackStack(Routes.PEOPLE, inclusive = false) },
                    onBack = navController::back,
                )
            }
        }
    }
}

/**
 * The five ways of looking at the same database. Drawn here rather than with
 * Material's bar, which breaks a word that does not fit in the middle
 * ("Personne/s") and shows where one is by a shade of colour: these words are
 * in the narrow face, stay in one piece, and the one that is open has a bar
 * over it as well.
 */
@Composable
private fun TabBar(route: String?, onOpen: (String) -> Unit) {
    val size = narrowLabelSize(15f)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                for (tab in tabs) {
                    val selected = tab.route == route
                    val colour = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onOpen(tab.route) }),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(3.dp)
                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                        )
                        Icon(tab.icon, null, tint = colour, modifier = Modifier.padding(top = 8.dp).size(26.dp))
                        Text(
                            text = stringResource(tab.label),
                            color = colour,
                            fontFamily = Condensed,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = size,
                            lineHeight = size * 1.27f,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun String.withId() = "$this/{${Routes.ID}}"

private fun String.withOptional(vararg names: String) = this + names.joinToString("&", prefix = "?") { "$it={$it}" }

private fun id() = navArgument(Routes.ID) { type = NavType.StringType }

private fun optional(name: String) = navArgument(name) {
    type = NavType.StringType
    defaultValue = ""
}

private fun NavBackStackEntry.text(name: String): String = arguments?.getString(name).orEmpty()

/** Still arriving at a screen, or already leaving it: a second tap belongs to the first, not to what comes next. */
private val NavHostController.settled: Boolean
    get() = currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private fun NavHostController.go(route: String) {
    if (settled) navigate(route)
}

private fun NavHostController.back() {
    if (settled) popBackStack()
}

/** Not [go]: a file picked in another app comes back a moment before this one is in front again. */
private fun NavHostController.look(file: Uri, container: AppContainer) {
    container.lookingAt.file = LookingAt.Waiting(file, fetched = true)
    navigate(Routes.RECEIVE) { launchSingleTop = true }
}

/**
 * Switching tabs should never pile the same screen up on the back stack.
 * [keepPlace] brings a tab back as it was left; without it the tab opens
 * afresh, for a button that asks it to show somebody in particular.
 */
private fun NavHostController.switchTo(route: String, keepPlace: Boolean = true) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = keepPlace }
    launchSingleTop = true
    restoreState = keepPlace
}
