package com.meyouww.app

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.lifecycle.LifecycleOwner
import com.meyouww.core.designsystem.component.LocalSnowPage
import com.meyouww.core.designsystem.component.LocalSnowTab
import com.meyouww.core.designsystem.component.wideScreen
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.navigation.NavBackStackEntry
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.meyouww.app.widget.DESTINATION_CREATE
import com.meyouww.app.widget.DESTINATION_PEOPLE
import com.meyouww.core.alarm.AlarmScheduler
import com.meyouww.core.designsystem.component.FloatingTabBar
import com.meyouww.core.designsystem.component.InkSpillBox
import com.meyouww.core.designsystem.component.PastelIcons
import com.meyouww.core.designsystem.component.TabBarItem
import com.meyouww.core.designsystem.component.SnowyPage
import com.meyouww.core.designsystem.component.WhityDeckCurtain
import com.meyouww.core.designsystem.scene.SkyBackdrop
import com.meyouww.core.designsystem.component.rememberInkSpill
import com.meyouww.core.designsystem.pet.LocalWhityCorner
import com.meyouww.core.designsystem.pet.WhityEarn
import com.meyouww.core.designsystem.pet.WhityPetStore
import com.meyouww.core.designsystem.pet.WhityVisit
import com.meyouww.core.designsystem.theme.LocalReducedMotion
import com.meyouww.core.notifications.chat.ChatNotifications
import com.meyouww.core.notifications.push.AndroidPushNotifications
import com.meyouww.feature.alarms.AlarmsScreen
import com.meyouww.feature.alarms.SendAlarmScreen
import com.meyouww.feature.chat.ChatListScreen
import com.meyouww.feature.chat.ChatScreen
import com.meyouww.feature.chat.IncomingShare
import com.meyouww.feature.chat.SafetyScreen
import com.meyouww.feature.chat.ShareToChatDialog
import com.meyouww.feature.friends.AddFriendScreen
import com.meyouww.feature.friends.BlockedScreen
import com.meyouww.feature.friends.ContactPermissionsScreen
import com.meyouww.feature.friends.FriendDetailScreen
import com.meyouww.feature.friends.TogetherPrompt
import com.meyouww.feature.friends.TogetherScreen
import com.meyouww.feature.friends.FriendsScreen
import com.meyouww.feature.home.AddEventScreen
import com.meyouww.feature.home.HomeScreen
import com.meyouww.feature.inbox.InboxHeart
import com.meyouww.feature.inbox.InboxScreen
import com.meyouww.feature.inbox.WaitingWallpapers
import com.meyouww.feature.inbox.WallpaperHistoryScreen
import com.meyouww.feature.onboarding.AgeCheckScreen
import com.meyouww.feature.onboarding.PermissionsScreen
import com.meyouww.feature.onboarding.ProfileSetupScreen
import com.meyouww.feature.onboarding.SignInScreen
import com.meyouww.feature.onboarding.WelcomeScreen
import com.meyouww.feature.settings.BackupRestorer
import com.meyouww.feature.settings.DeliverySetupScreen
import com.meyouww.feature.settings.LegalLinks
import com.meyouww.feature.settings.LicensesScreen
import com.meyouww.feature.settings.SettingsScreen
import com.meyouww.feature.settings.SystemSettings
import com.meyouww.core.designsystem.component.SkyIcons
import com.meyouww.feature.cycle.SpaceTab
import com.meyouww.feature.studio.DraftsScreen
import com.meyouww.feature.studio.PreviewScreen
import com.meyouww.feature.studio.StudioScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable private data object WelcomeRoute
@Serializable private data object SignInRoute
/** Home, People and Create: three pages you can swipe between. */
@Serializable private data object TabsRoute
@Serializable private data object FriendsRoute
@Serializable private data object InboxRoute
@Serializable private data class AddFriendRoute(val prefill: String? = null)
@Serializable private data class FriendDetailRoute(val id: String)
@Serializable private data class PermissionsRoute(val id: String)
@Serializable private data class TogetherRoute(val id: String)
@Serializable private data object BlockedRoute
@Serializable private data class StudioRoute(val draftId: String? = null, val friendId: String? = null, val photo: Boolean = false)
@Serializable private data class PreviewRoute(val draftId: String, val friendId: String? = null)
@Serializable private data class AddEventRoute(val date: String)
@Serializable private data object AlarmsRoute
@Serializable private data class SendAlarmRoute(val peerId: String? = null)
@Serializable private data class ChatRoute(val conversationId: String? = null, val peerId: String? = null)
@Serializable private data class SafetyRoute(val peerId: String)
@Serializable private data object WallpaperHistoryRoute
@Serializable private data object SettingsRoute
@Serializable private data object DeliverySetupRoute
@Serializable private data object LicensesRoute

/** Top-level switch between the signed-out flow, onboarding steps and the main app. */
@Composable
fun MeyouwwApp(
    viewModel: AppViewModel,
    pendingDestination: MutableStateFlow<String?>,
    pendingShare: MutableStateFlow<IncomingShare?> = MutableStateFlow(null),
) {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    com.meyouww.core.designsystem.theme.OnReconnect { viewModel.recheck() }
    // Surface sets the default text colour for the theme (needed for dark mode).
    // The sky (or starry night) behind every screen, as on the Kuchhu-chan site.
    // In the Living Sky look it is a 3D sky with a garden, where the phone can draw one.
    SkyBackdrop(Modifier.fillMaxSize()) { Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        CompositionLocalProvider(LocalSnowPage provides ::snowPage) { SnowyPage { when (phase) {
            AppPhase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                com.meyouww.core.designsystem.component.WhityLoading(stringResource(R.string.loading_account))
            }
            AppPhase.SignedOut -> SignedOutNav()
            // Google's birthday is the only age check; nobody types an age.
            AppPhase.NeedsAgeGate -> LegalAware { terms, privacy ->
                AgeCheckScreen(onDone = viewModel::recheck, onOpenTerms = terms, onOpenPrivacy = privacy)
            }
            AppPhase.NeedsProfile -> ProfileSetupScreen(onDone = viewModel::recheck)
            AppPhase.NeedsPermissions -> PermissionsScreen(onDone = viewModel::permissionsDone)
            // Signed in: holding Whity anywhere opens her corner.
            AppPhase.Ready -> CompositionLocalProvider(LocalWhityCorner provides true) { MainNav(pendingDestination, pendingShare) }
        } } }
        // A notification or a share is somewhere to be: no waiting for the cards then.
        WhityDeckCurtain(loading = phase == AppPhase.Loading, hurry = { pendingDestination.value != null || pendingShare.value != null })
    } }
}

/** The same page of the same friend has the same name after a restart. Nobody's id is in it. */
private fun snowPage(owner: LifecycleOwner): String {
    val entry = owner as? NavBackStackEntry ?: return ""
    val with = entry.arguments?.let { b -> entry.destination.arguments.keys.sorted().mapNotNull { @Suppress("DEPRECATION") b.get(it)?.toString() } }.orEmpty()
    return Integer.toHexString((listOf(entry.destination.route) + with).hashCode())
}

@Composable
private fun LegalAware(content: @Composable (terms: () -> Unit, privacy: () -> Unit) -> Unit) {
    val context = LocalContext.current
    content({ SystemSettings.web(context, LegalLinks.TERMS) }, { SystemSettings.web(context, LegalLinks.PRIVACY) })
}

@Composable
private fun SignedOutNav() {
    val nav = rememberNavController()
    val reducedMotion = LocalReducedMotion.current
    NavHost(
        navController = nav,
        startDestination = WelcomeRoute,
        enterTransition = { if (reducedMotion) EnterTransition.None else slideInHorizontally(screenSlide()) { it } },
        exitTransition = { if (reducedMotion) ExitTransition.None else slideOutHorizontally(screenSlide()) { -it } },
        popEnterTransition = { if (reducedMotion) EnterTransition.None else slideInHorizontally(screenSlide()) { -it } },
        popExitTransition = { if (reducedMotion) ExitTransition.None else slideOutHorizontally(screenSlide()) { it } },
        // The back swipe plays the same slide (Navigation's own default shrinks the screen over the one behind).
        predictivePopEnterTransition = { _ -> if (reducedMotion) EnterTransition.None else slideInHorizontally(screenSlide()) { -it } },
        predictivePopExitTransition = { _ -> if (reducedMotion) ExitTransition.None else slideOutHorizontally(screenSlide()) { it } },
    ) {
        composable<WelcomeRoute> {
            // Sign in with Google: its birthday is the age check.
            WelcomeScreen(onGetStarted = { nav.navigate(SignInRoute) })
        }
        composable<SignInRoute> {
            // When the code is verified the session changes and MeyouwwApp moves on by itself.
            LegalAware { terms, privacy -> SignInScreen(onSignedIn = {}, onOpenTerms = terms, onOpenPrivacy = privacy) }
        }
    }
}

/** The main app: Home, People and Create (swipe between them), plus the screens they open. */
@Composable
private fun MainNav(pendingDestination: MutableStateFlow<String?>, pendingShare: MutableStateFlow<IncomingShare?>) {
    val nav = rememberNavController()
    // A second back tap or a late completion must never pop the tabs off the root.
    fun back() {
        if (nav.previousBackStackEntry != null && nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
            nav.popBackStack()
        }
    }
    // A phone with no chats yet: offer once to bring them back from Google Drive.
    BackupRestorer()
    // Shared from another app: ask who it is for, send it, then open that chat.
    val share by pendingShare.collectAsStateWithLifecycle()
    share?.let { shared ->
        ShareToChatDialog(
            share = shared,
            onDismiss = { pendingShare.value = null },
            onSent = { conversationId ->
                pendingShare.value = null
                nav.navigate(ChatRoute(conversationId = conversationId)) { launchSingleTop = true }
            },
        )
    }
    val reducedMotion = LocalReducedMotion.current
    val destination by pendingDestination.collectAsStateWithLifecycle()
    LaunchedEffect(destination) {
        val target = destination ?: return@LaunchedEffect
        // Tabs (from the widget) are opened below, once the pager exists.
        if (target.startsWith("tab:")) return@LaunchedEffect
        when {
            target == AndroidPushNotifications.DESTINATION_DELIVERY_SETUP -> nav.navigate(DeliverySetupRoute) { launchSingleTop = true }
            target == AndroidPushNotifications.DESTINATION_INBOX -> nav.navigate(InboxRoute) { launchSingleTop = true }
            target.startsWith(DESTINATION_ADD_FRIEND) -> nav.navigate(AddFriendRoute(target.removePrefix(DESTINATION_ADD_FRIEND))) { launchSingleTop = true }
            target == AlarmScheduler.DESTINATION_ALARMS -> nav.navigate(AlarmsRoute) { launchSingleTop = true }
            target.startsWith(ChatNotifications.DESTINATION_PREFIX) ->
                nav.navigate(ChatRoute(conversationId = target.removePrefix(ChatNotifications.DESTINATION_PREFIX))) { launchSingleTop = true }
        }
        pendingDestination.value = null
    }
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination
    val onTabs = current?.hasRoute<TabsRoute>() == true
    val onTab = onTabs || current?.hasRoute<FriendsRoute>() == true
    val tabs = rememberPagerState(pageCount = { TAB_COUNT })
    val scope = rememberCoroutineScope()
    // Tapping a tab from a screen opened on top (Requests) goes back to the tabs first.
    val openTab: (Int) -> Unit = { page ->
        if (!onTabs) nav.popBackStack<TabsRoute>(inclusive = false)
        scope.launch { if (reducedMotion) tabs.scrollToPage(page) else tabs.animateScrollToPage(page) }
    }
    LaunchedEffect(destination) {
        when (destination) {
            DESTINATION_PEOPLE -> openTab(TAB_PEOPLE)
            DESTINATION_CREATE -> openTab(TAB_CREATE)
            else -> return@LaunchedEffect
        }
        pendingDestination.value = null
    }
    val chatBadge: ChatBadgeViewModel = hiltViewModel()
    val unreadChats by chatBadge.unread.collectAsStateWithLifecycle()
    // A newer version on GitHub: Whity tells about it, and a tap on her bubble opens the pop-up.
    val updates: UpdateViewModel = hiltViewModel()
    UpdatePrompt(updates)
    WhatsNewPrompt(updates)
    // After this update: one question, for all friends, and never over another one or a call.
    val news by updates.whatsNew.collectAsStateWithLifecycle()
    val updating by updates.prompt.collectAsStateWithLifecycle()
    TogetherPrompt(active = onTabs && tabs.currentPage == TAB_HOME && news == null && !updating && share == null && !com.meyouww.core.calls.InCall())
    // Friends see "online" while the app is on screen, "last seen" after.
    val presence: PresenceViewModel = hiltViewModel()
    // Sending a doodle or setting a reminder or alarm earns Whity a treat (one of each a day).
    val whityContext = LocalContext.current
    // The sketch pad opens through ink, from wherever it was tapped.
    val ink = rememberInkSpill()
    fun sketch(route: StudioRoute) {
        scope.launch { ink.run { nav.navigate(route) { launchSingleTop = true } } }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                presence.beat()
                delay(PresenceViewModel.INTERVAL_MS)
            }
        }
    }

    InkSpillBox(ink) { Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            // Screens slide in from the right and back out as you swipe back (the predictive
            // back gesture plays the same slide along with your finger). Screens are see-through
            // over the shared sky, so the two always sit side by side, full width, never on top of
            // each other: a short slide with a cross-fade showed both screens at once mid-gesture.
            // Living Sky: short jobs (a new plan, adding a friend) rise from the bottom as sheets
            // while the screen behind fades back; everything else slides sideways as before.
            val living = MeyouwwTheme.crayon.living
            // On a wide screen the chats stay beside the open one, so going from one to another moves nothing.
            val wide = wideScreen
            fun beside(from: NavBackStackEntry, to: NavBackStackEntry) = wide && from.destination.hasRoute<ChatRoute>() && to.destination.hasRoute<ChatRoute>()
            fun sheet(entry: NavBackStackEntry) = living && (entry.destination.hasRoute<AddEventRoute>() || entry.destination.hasRoute<AddFriendRoute>())
            NavHost(
                navController = nav,
                startDestination = TabsRoute,
                enterTransition = {
                    when {
                        reducedMotion || beside(initialState, targetState) || targetState.destination.hasRoute<StudioRoute>() -> EnterTransition.None
                        sheet(targetState) -> slideInVertically(sheetRise()) { it / 2 } + fadeIn(tween(180))
                        else -> slideInHorizontally(screenSlide()) { it }
                    }
                },
                exitTransition = {
                    when {
                        reducedMotion || beside(initialState, targetState) || targetState.destination.hasRoute<StudioRoute>() -> ExitTransition.None
                        sheet(targetState) -> fadeOut(tween(220))
                        else -> slideOutHorizontally(screenSlide()) { -it }
                    }
                },
                popEnterTransition = {
                    when {
                        reducedMotion -> EnterTransition.None
                        sheet(initialState) -> fadeIn(tween(220))
                        else -> slideInHorizontally(screenSlide()) { -it }
                    }
                },
                popExitTransition = {
                    when {
                        reducedMotion -> ExitTransition.None
                        sheet(initialState) -> slideOutVertically(sheetRise()) { it / 2 } + fadeOut(tween(180))
                        else -> slideOutHorizontally(screenSlide()) { it }
                    }
                },
                // The back swipe follows your finger with the same slides. Navigation's own default
                // shrinks the leaving screen over the one behind, and as both are see-through over
                // the sky, a chat showed through People mid-swipe.
                predictivePopEnterTransition = { _ ->
                    when {
                        reducedMotion -> EnterTransition.None
                        sheet(initialState) -> fadeIn(tween(220))
                        else -> slideInHorizontally(screenSlide()) { -it }
                    }
                },
                predictivePopExitTransition = { _ ->
                    when {
                        reducedMotion -> ExitTransition.None
                        sheet(initialState) -> slideOutVertically(sheetRise()) { it / 2 } + fadeOut(tween(180))
                        else -> slideOutHorizontally(screenSlide()) { it }
                    }
                },
            ) {
                composable<TabsRoute> {
                    // Back from People or Create goes to Home first, then leaves the app.
                    BackHandler(enabled = tabs.currentPage != TAB_HOME) { openTab(TAB_HOME) }
                    HorizontalPager(state = tabs, key = { it }, modifier = Modifier.fillMaxSize()) { page ->
                        CompositionLocalProvider(LocalSnowTab provides page.toString()) { when (page) {
                            TAB_HOME -> HomeTab(nav, updates)
                            TAB_PEOPLE -> ChatListScreen(
                                onOpenChat = { nav.navigate(ChatRoute(conversationId = it)) },
                                onStartChat = { nav.navigate(ChatRoute(peerId = it)) },
                                onAddFriend = { nav.navigate(AddFriendRoute()) },
                                onManageFriends = { nav.navigate(FriendsRoute) },
                            )
                            else -> SpaceTab(
                                doodles = { switcher, subtitle ->
                                    DraftsScreen(onNew = { sketch(StudioRoute()) }, onOpen = { sketch(StudioRoute(it)) }, switcher = switcher, subtitle = subtitle)
                                },
                                onDoodleFor = { sketch(StudioRoute(friendId = it)) },
                                onPlan = { nav.navigate(AddEventRoute(it.toString())) },
                            )
                        } }
                    }
                }
                composable<StudioRoute> { entry ->
                    val route = entry.toRoute<StudioRoute>()
                    StudioScreen(
                        draftId = route.draftId,
                        onBack = { back() },
                        onPreview = { nav.navigate(PreviewRoute(it, route.friendId)) },
                        startWithPhoto = route.photo,
                    )
                }
                composable<PreviewRoute> { entry ->
                    val route = entry.toRoute<PreviewRoute>()
                    PreviewScreen(
                        draftId = route.draftId,
                        friendId = route.friendId,
                        onBack = { back() },
                        // After sending, go back to wherever drawing started: a chat, a friend's page or Create.
                        onSent = {
                            WhityPetStore.earn(whityContext, WhityEarn.Doodle)
                            if (!nav.popBackStack<StudioRoute>(inclusive = true)) back()
                        },
                    )
                }
                composable<FriendsRoute> {
                    FriendsScreen(
                        onAddFriend = { nav.navigate(AddFriendRoute()) },
                        onOpenFriend = { nav.navigate(ChatRoute(peerId = it)) },
                        onOpenBlocked = { nav.navigate(BlockedRoute) },
                    )
                }
                composable<InboxRoute> {
                    InboxScreen(
                        onBack = { back() },
                        onOpenFriend = { nav.navigate(FriendDetailRoute(it)) },
                        onOpenHistory = { nav.navigate(WallpaperHistoryRoute) },
                    )
                }
                composable<ChatRoute> { entry ->
                    val route = entry.toRoute<ChatRoute>()
                    val chat = @Composable {
                        ChatScreen(
                            conversationId = route.conversationId,
                            peerId = route.peerId,
                            onBack = { back() },
                            onOpenSafety = { nav.navigate(SafetyRoute(it)) },
                            onDraw = { sketch(StudioRoute(friendId = it)) },
                            onSendPhoto = { sketch(StudioRoute(friendId = it, photo = true)) },
                            onAlarm = { nav.navigate(SendAlarmRoute(it)) },
                            onReminder = { nav.navigate(AddEventRoute(LocalDate.now().toString())) },
                            onOpenFriend = { nav.navigate(FriendDetailRoute(it)) },
                            onTogether = { nav.navigate(TogetherRoute(it)) },
                        )
                    }
                    if (!wide) {
                        chat()
                    } else {
                        fun swap(to: ChatRoute) = nav.navigate(to) { popUpTo<ChatRoute> { inclusive = true } }
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.width(380.dp)) {
                                ChatListScreen(
                                    onOpenChat = { if (it != route.conversationId) swap(ChatRoute(conversationId = it)) },
                                    onStartChat = { if (it != route.peerId) swap(ChatRoute(peerId = it)) },
                                    onAddFriend = { nav.navigate(AddFriendRoute()) },
                                    onManageFriends = { nav.navigate(FriendsRoute) },
                                )
                            }
                            Box(Modifier.weight(1f)) { chat() }
                        }
                    }
                }
                composable<AddEventRoute> { entry ->
                    AddEventScreen(
                        initialDate = runCatching { LocalDate.parse(entry.toRoute<AddEventRoute>().date) }.getOrDefault(LocalDate.now()),
                        onBack = { back() },
                        onDone = {
                            WhityPetStore.earn(whityContext, WhityEarn.Reminder)
                            back()
                        },
                    )
                }
                composable<AlarmsRoute> {
                    AlarmsScreen(onBack = { back() }, onSetForMe = { nav.navigate(SendAlarmRoute()) })
                }
                composable<SendAlarmRoute> { entry ->
                    SendAlarmScreen(
                        peerId = entry.toRoute<SendAlarmRoute>().peerId,
                        onBack = { back() },
                        onDone = {
                            WhityPetStore.earn(whityContext, WhityEarn.Reminder)
                            back()
                        },
                    )
                }
                composable<SafetyRoute> { entry ->
                    SafetyScreen(peerId = entry.toRoute<SafetyRoute>().peerId, onBack = { back() })
                }
                composable<WallpaperHistoryRoute> {
                    WallpaperHistoryScreen(onBack = { back() })
                }
                composable<AddFriendRoute> { entry ->
                    AddFriendScreen(prefill = entry.toRoute<AddFriendRoute>().prefill, onBack = { back() })
                }
                composable<FriendDetailRoute> { entry ->
                    FriendDetailScreen(
                        friendId = entry.toRoute<FriendDetailRoute>().id,
                        onBack = { back() },
                        onOpenPermissions = { nav.navigate(PermissionsRoute(it)) },
                        onDraw = { sketch(StudioRoute(friendId = it)) },
                        onSendPhoto = { sketch(StudioRoute(friendId = it, photo = true)) },
                        onChat = { nav.navigate(ChatRoute(peerId = it)) },
                        onAlarm = { nav.navigate(SendAlarmRoute(it)) },
                        onTogether = { nav.navigate(TogetherRoute(it)) },
                    )
                }
                composable<TogetherRoute> { entry -> TogetherScreen(friendId = entry.toRoute<TogetherRoute>().id, onBack = { back() }, onOpenFriend = { nav.navigate(TogetherRoute(it)) }) }
                composable<PermissionsRoute> { entry ->
                    ContactPermissionsScreen(contactId = entry.toRoute<PermissionsRoute>().id, onBack = { back() })
                }
                composable<BlockedRoute> { BlockedScreen(onBack = { back() }) }
                composable<SettingsRoute> {
                    SettingsScreen(
                        onBack = { back() },
                        onOpenDeliverySetup = { nav.navigate(DeliverySetupRoute) },
                        onOpenLicenses = { nav.navigate(LicensesRoute) },
                        updates = { SelfUpdateCard(updates) },
                    )
                }
                composable<DeliverySetupRoute> { DeliverySetupScreen(onBack = { back() }) }
                composable<LicensesRoute> { LicensesScreen(onBack = { back() }) }
            }
            // Now and then Whity pops up from the bottom of a screen she doesn't live on, with
            // something to say. Each arrival on one of these screens is a new chance.
            val visitSpot: String? = when {
                onTabs && tabs.currentPage == TAB_CREATE -> "create:" + backStack?.id
                current?.hasRoute<InboxRoute>() == true ||
                    current?.hasRoute<AlarmsRoute>() == true ||
                    current?.hasRoute<FriendsRoute>() == true ||
                    current?.hasRoute<FriendDetailRoute>() == true ||
                    current?.hasRoute<WallpaperHistoryRoute>() == true -> backStack?.id
                else -> null
            }
            WhityVisit(
                spot = visitSpot,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(if (onTab) Modifier else Modifier.navigationBarsPadding())
                    .padding(start = 12.dp),
            )
        }
        if (onTab) {
            val peopleSelected = (onTabs && tabs.currentPage == TAB_PEOPLE) || current?.hasRoute<FriendsRoute>() == true
            val newCount = if (unreadChats > 0) pluralStringResource(R.plurals.tab_badge, unreadChats, unreadChats) else null
            FloatingTabBar(
                items = listOf(
                    TabBarItem(
                        label = stringResource(R.string.tab_home),
                        icon = PastelIcons.Home,
                        selected = onTabs && tabs.currentPage == TAB_HOME,
                        onClick = { openTab(TAB_HOME) },
                    ),
                    TabBarItem(
                        label = stringResource(R.string.tab_chats),
                        icon = PastelIcons.Chat,
                        selected = peopleSelected,
                        onClick = { openTab(TAB_PEOPLE) },
                        badge = unreadChats,
                        badgeDescription = newCount,
                    ),
                    TabBarItem(
                        label = stringResource(R.string.tab_create),
                        icon = if (MeyouwwTheme.crayon.living) SkyIcons.Spark else PastelIcons.Pencil,
                        selected = onTabs && tabs.currentPage == TAB_CREATE,
                        onClick = { openTab(TAB_CREATE) },
                    ),
                ),
            )
        }
    } }
}

private const val TAB_HOME = 0
private const val TAB_PEOPLE = 1
private const val TAB_CREATE = 2
private const val TAB_COUNT = 3

/** One easing for every screen change, so pushes, pops and the back gesture feel the same. */
private fun <T> screenSlide() = tween<T>(durationMillis = 300, easing = FastOutSlowInEasing)

@Composable
private fun HomeTab(nav: NavHostController, updates: UpdateViewModel) {
    HomeScreen(
        onOpenSettings = { nav.navigate(SettingsRoute) },
        onOpenDeliverySetup = { nav.navigate(DeliverySetupRoute) },
        onAddFriend = { nav.navigate(AddFriendRoute()) },
        onAddEvent = { nav.navigate(AddEventRoute(it.toString())) },
        heart = { InboxHeart(onClick = { nav.navigate(InboxRoute) }) },
        onAlarms = { nav.navigate(AlarmsRoute) },
        banner = {
            UpdateBanner(updates)
            WaitingWallpapers(onOpenInbox = { nav.navigate(InboxRoute) })
        },
    )
}

/** Prefix for "open Add friend with this ID" (invite links and QR codes). */
const val DESTINATION_ADD_FRIEND = "add_friend:"

/** Living Sky: a sheet rising, a soft spring that settles without bouncing past. */
private fun <T> sheetRise() = spring<T>(dampingRatio = 0.86f, stiffness = 320f)
