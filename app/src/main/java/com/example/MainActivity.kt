package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.MediaCatalogRepository
import com.example.data.ThemePreferenceRepository
import com.example.data.UserVaultRepository
import com.example.data.local.CineVaultDatabase
import com.example.model.WatchStatus
import com.example.ui.CineVaultViewModel
import com.example.ui.UiState
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.ForYouScreen
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.CineVaultTheme

const val ROUTE_DISCOVER = "discover"
const val ROUTE_SEARCH = "search"
const val ROUTE_FOR_YOU = "for_you"
const val ROUTE_VAULT = "vault"
const val ROUTE_DETAIL = "detail/{mediaId}"

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TopLevelDestinations = listOf(
    TopLevelDestination(
        route = ROUTE_DISCOVER,
        labelRes = R.string.nav_discover,
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_discover",
    ),
    TopLevelDestination(
        route = ROUTE_SEARCH,
        labelRes = R.string.nav_search,
        selectedIcon = Icons.Filled.Search,
        unselectedIcon = Icons.Outlined.Search,
        testTag = "nav_search",
    ),
    TopLevelDestination(
        route = ROUTE_FOR_YOU,
        labelRes = R.string.nav_for_you,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_for_you",
    ),
    TopLevelDestination(
        route = ROUTE_VAULT,
        labelRes = R.string.nav_vault,
        selectedIcon = Icons.Filled.Bookmarks,
        unselectedIcon = Icons.Outlined.Bookmarks,
        testTag = "nav_vault",
    ),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CineVaultApp()
        }
    }
}

@Composable
private fun CineVaultApp() {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: CineVaultViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = CineVaultDatabase.getInstance(app)
                CineVaultViewModel(
                    catalogRepository = MediaCatalogRepository(),
                    vaultRepository = UserVaultRepository(db.cineVaultDao()),
                    themeRepository = ThemePreferenceRepository(app),
                )
            }
        },
    )

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val watchHistoryState by viewModel.watchHistoryState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val userReviewsState by viewModel.userReviewsState.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in TopLevelDestinations.map { it.route }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openDetail: (String) -> Unit = { mediaId ->
        viewModel.openMediaDetail(mediaId)
        navController.navigate("detail/${Uri.encode(mediaId)}")
    }

    CineVaultTheme(themeMode = themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showTopLevelNav && !useNavRail) {
                        NavigationBar {
                            TopLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (showTopLevelNav && useNavRail) {
                        NavigationRail {
                            TopLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DISCOVER,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable(ROUTE_DISCOVER) {
                            DiscoverScreen(
                                discoveryState = discoveryState,
                                recommendations = recommendations,
                                themeMode = themeMode,
                                onToggleTheme = viewModel::setThemeMode,
                                onSelectGenre = viewModel::selectDiscoveryGenre,
                                onSelectLanguage = viewModel::selectDiscoveryLanguage,
                                onSelectYear = viewModel::selectDiscoveryYear,
                                onRefresh = viewModel::loadDiscoveryFeed,
                                onSearchBarClick = { navigateToTab(ROUTE_SEARCH) },
                                onOpenForYou = { navigateToTab(ROUTE_FOR_YOU) },
                                onMediaClick = openDetail,
                            )
                        }

                        composable(ROUTE_SEARCH) {
                            SearchScreen(
                                searchState = searchState,
                                onQueryChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::updateSearchFilter,
                                onLanguageChange = viewModel::updateSearchLanguage,
                                onGenreChange = viewModel::updateSearchGenre,
                                onSubmitSearch = viewModel::executeImmediateSearch,
                                onMediaClick = openDetail,
                            )
                        }

                        composable(ROUTE_FOR_YOU) {
                            val historyList = (watchHistoryState as? UiState.Success)?.data.orEmpty()
                            ForYouScreen(
                                recommendations = recommendations,
                                watchHistory = historyList,
                                favoriteGenres = userProfile?.favoriteGenres.orEmpty(),
                                onToggleFavoriteGenre = viewModel::toggleFavoriteGenre,
                                onQuickWatchlist = { media ->
                                    viewModel.saveWatchStatus(media, WatchStatus.WATCHLIST)
                                },
                                onMediaClick = openDetail,
                            )
                        }

                        composable(ROUTE_VAULT) {
                            VaultScreen(
                                userDisplayName = userProfile?.displayName?.takeIf { it.isNotBlank() } ?: "Cinephile",
                                watchHistoryState = watchHistoryState,
                                userReviewsState = userReviewsState,
                                themeMode = themeMode,
                                onSetThemeMode = viewModel::setThemeMode,
                                onUpdateDisplayName = viewModel::updateDisplayName,
                                onMediaClick = openDetail,
                                onRemoveWatchEntry = viewModel::removeWatchEntry,
                                onDeleteReview = viewModel::deleteReview,
                            )
                        }

                        composable(
                            route = ROUTE_DETAIL,
                            arguments = listOf(navArgument("mediaId") { type = NavType.StringType }),
                        ) { backStackEntry ->
                            val mediaId = backStackEntry.arguments?.getString("mediaId").orEmpty()
                            LaunchedEffect(mediaId) {
                                if (mediaId.isNotBlank() && detailState.media?.id != mediaId) {
                                    viewModel.openMediaDetail(mediaId)
                                }
                            }
                            val historyList = (watchHistoryState as? UiState.Success)?.data.orEmpty()
                            val existingEntry = historyList.firstOrNull { it.mediaId == mediaId }
                            MediaDetailScreen(
                                detailState = detailState,
                                existingWatchEntry = existingEntry,
                                onBack = { navController.popBackStack() },
                                onSaveWatchStatus = viewModel::saveWatchStatus,
                                onRemoveWatchEntry = viewModel::removeWatchEntry,
                                onSubmitReview = viewModel::submitReview,
                                onDeleteReview = viewModel::deleteReview,
                            )
                        }
                    }
                }
            }
        }
    }
}
