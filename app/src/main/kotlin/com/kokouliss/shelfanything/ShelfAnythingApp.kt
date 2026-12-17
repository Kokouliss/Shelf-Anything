package com.kokouliss.shelfanything

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kokouliss.shelfanything.core.data.log.AppLog
import com.kokouliss.shelfanything.core.domain.model.Shelf
import com.kokouliss.shelfanything.core.domain.model.User
import com.kokouliss.shelfanything.core.domain.repository.AuthRepository
import com.kokouliss.shelfanything.core.domain.repository.ShelfRepository
import com.kokouliss.shelfanything.core.ui.component.AppIcons
import com.kokouliss.shelfanything.core.ui.component.EmptyState
import com.kokouliss.shelfanything.core.ui.component.LoadingBox
import com.kokouliss.shelfanything.core.ui.theme.Motion
import com.kokouliss.shelfanything.core.ui.theme.ShelfAnythingTheme
import com.kokouliss.shelfanything.core.ui.theme.pageChange
import com.kokouliss.shelfanything.core.ui.theme.rememberReducedMotion
import com.kokouliss.shelfanything.feature.auth.HelpKey
import com.kokouliss.shelfanything.feature.auth.LogsKey
import com.kokouliss.shelfanything.feature.auth.SettingsKey
import com.kokouliss.shelfanything.feature.auth.SignInRoute
import com.kokouliss.shelfanything.feature.auth.WhatsNew
import com.kokouliss.shelfanything.feature.auth.WhatsNewDialog
import com.kokouliss.shelfanything.feature.auth.settingsEntries
import com.kokouliss.shelfanything.feature.shelves.AddItemKey
import com.kokouliss.shelfanything.feature.shelves.HomeKey
import com.kokouliss.shelfanything.feature.shelves.ItemKey
import com.kokouliss.shelfanything.feature.shelves.ShelfKey
import com.kokouliss.shelfanything.feature.shelves.ShelfPickerRoute
import com.kokouliss.shelfanything.feature.shelves.SearchKey
import com.kokouliss.shelfanything.feature.shelves.shelvesEntries
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

internal enum class AuthState { Loading, SignedOut, SignedIn }

@HiltViewModel
internal class AppViewModel @Inject constructor(authRepository: AuthRepository, shelves: ShelfRepository) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.currentUser
        .map { user -> if (user == null) AuthState.SignedOut else AuthState.SignedIn }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthState.Loading)

    val shelvesPicked: StateFlow<Boolean?> = shelvesPicked(authRepository.currentUser, shelves.enabledShelves)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * Null until the store answered for the signed-in person; false on the first launch, before any
 * shelf was picked. Signed out it is null as well: the store says "none" then, and keeping that
 * answer showed the shelf picker for a moment after every sign-in.
 */
internal fun shelvesPicked(user: Flow<User?>, enabledShelves: Flow<Set<Shelf>?>): Flow<Boolean?> =
    user.map { it?.id }.distinctUntilChanged().flatMapLatest { uid ->
        if (uid == null) flowOf(null) else enabledShelves.map<Set<Shelf>?, Boolean?> { it != null }.onStart { emit(null) }
    }

/** The big states of the app, one screen each. */
private enum class Screen { Loading, SignedOut, PickShelves, Main }

/** [opened] on a fresh start of the app, not after a rotation. */
@Composable
internal fun ShelfAnythingApp(opened: Boolean, viewModel: AppViewModel = hiltViewModel()) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val shelvesPicked by viewModel.shelvesPicked.collectAsStateWithLifecycle()
    LaunchedEffect(authState, shelvesPicked) { AppLog.i("App", "Auth $authState, shelves picked: $shelvesPicked") }
    // Just opened, the app shows one whole loop of the loader, however fast it knows who is signed
    // in: Firebase answers from its cache within a frame or two. The screen fades in over the loop's
    // last part, where the pieces fade too. Not with animations off.
    val still = rememberReducedMotion()
    var opening by remember { mutableStateOf(opened && !still) }
    if (opening) LaunchedEffect(Unit) {
        delay((Motion.LOADER_LOOP - Motion.LONG).toLong())
        opening = false
    }
    val screen = when {
        opening || authState == AuthState.Loading -> Screen.Loading
        authState == AuthState.SignedOut -> Screen.SignedOut
        shelvesPicked == null -> Screen.Loading
        shelvesPicked == false -> Screen.PickShelves
        else -> Screen.Main
    }
    Crossfade(screen, animationSpec = tween(Motion.LONG), label = "screen") { current ->
        when (current) {
            Screen.Loading -> Surface { LoadingBox() }
            Screen.SignedOut -> SignInRoute()
            Screen.PickShelves -> ShelfPickerRoute()
            Screen.Main -> SignedInNavigation()
        }
    }
}

@Composable
private fun SignedInNavigation() {
    val backStack = rememberNavBackStack(HomeKey)
    val goBack: () -> Unit = { backStack.removeLastOrNull() }
    val current = backStack.lastOrNull()
    LaunchedEffect(current) { AppLog.i("Nav", "Screen $current") }

    // Deeper comes in from the right, back from the left, also under a back swipe.
    val slide = !rememberReducedMotion()
    NavDisplay(
        backStack = backStack,
        onBack = goBack,
        transitionSpec = { pageChange(forward = true, slide) },
        popTransitionSpec = { pageChange(forward = false, slide) },
        predictivePopTransitionSpec = { pageChange(forward = false, slide) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            shelvesEntries(
                onBack = goBack,
                onOpenShelf = { shelf -> backStack.add(ShelfKey(shelf)) },
                onAddItem = { shelf -> backStack.add(AddItemKey(shelf)) },
                onOpenItem = { id -> backStack.add(ItemKey(id)) },
                onItemAdded = { id ->
                    // The new item takes the place of the add screen, so back goes to the shelf.
                    backStack.removeLastOrNull()
                    backStack.add(ItemKey(id))
                },
                onOpenSettings = { backStack.add(SettingsKey) },
                onOpenSearch = { backStack.add(SearchKey) },
            )
            settingsEntries(onBack = goBack, onOpenLogs = { backStack.add(LogsKey) }, onOpenHelp = { backStack.add(HelpKey) })
        },
    )
    // Once after an update: what it brought. The list stays reachable from the build row in Settings.
    val context = LocalContext.current
    var showWhatsNew by remember { mutableStateOf(WhatsNew.isUnseen(context)) }
    if (showWhatsNew) {
        WhatsNewDialog(
            onDismiss = {
                showWhatsNew = false
                WhatsNew.markSeen(context)
            },
        )
    } else {
        RatingPrompt()
    }
}

/** Shown by builds made without `app/google-services.json`, instead of crashing on the first Firebase call. */
@Composable
internal fun SetupNeededScreen() {
    Surface {
        EmptyState(
            icon = AppIcons.Refresh,
            title = stringResource(R.string.setup_needed_title),
            body = stringResource(R.string.setup_needed_body),
        )
    }
}

@PreviewLightDark
@Composable
private fun SetupNeededScreenPreview() {
    ShelfAnythingTheme { SetupNeededScreen() }
}
