package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.example.navigation.BookmarksRoute
import com.example.navigation.HistoryRoute
import com.example.navigation.HomeRoute
import com.example.navigation.LibraryRoute
import com.example.navigation.NavUriCodec
import com.example.navigation.PdfViewerRoute
import com.example.navigation.PlayerRoute
import com.example.navigation.SettingsRoute
import com.example.navigation.SubjectDetailRoute
import com.example.navigation.SubjectsRoute
import com.example.navigation.VideoShotsRoute
import com.example.ui.components.AetherBottomBar
import com.example.ui.components.AetherNavigationRail
import com.example.ui.components.AetherTopTab
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.KEY_DARK_THEME
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SETTINGS_PREFS_NAME
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubjectDetailScreen
import com.example.ui.screens.SubjectListScreen
import com.example.ui.screens.VideoShotsScreen
import com.example.ui.theme.AetherTheme
import com.example.ui.theme.ThemeConfig
import com.example.viewmodel.VideoViewModel
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
        ThemeConfig.isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, true)

        enableEdgeToEdge()
        setContent {
            AetherTheme {
                AetherApp()
            }
        }
    }
}

@Composable
private fun AetherApp(
    videoViewModel: VideoViewModel = koinViewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val isFullScreenRoute = destination?.hasRoute<PlayerRoute>() == true ||
        destination?.hasRoute<PdfViewerRoute>() == true ||
        destination?.hasRoute<VideoShotsRoute>() == true

    val selectedTab = when {
        destination?.hasRoute<SettingsRoute>() == true -> AetherTopTab.SETTINGS
        destination?.hasRoute<LibraryRoute>() == true ||
            destination?.hasRoute<SubjectsRoute>() == true ||
            destination?.hasRoute<SubjectDetailRoute>() == true ||
            destination?.hasRoute<HistoryRoute>() == true ||
            destination?.hasRoute<BookmarksRoute>() == true -> AetherTopTab.LIBRARY
        else -> AetherTopTab.HOME
    }

    fun navigateToTopTab(tab: AetherTopTab) {
        val targetRoute: Any = when (tab) {
            AetherTopTab.HOME -> HomeRoute
            AetherTopTab.LIBRARY -> LibraryRoute
            AetherTopTab.SETTINGS -> SettingsRoute
        }
        if (tab == selectedTab && tab == AetherTopTab.LIBRARY && destination?.hasRoute<LibraryRoute>() != true) {
            navController.popBackStack<LibraryRoute>(inclusive = false)
            return
        }
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openPlayer(uri: String, startPosition: Long = -1L, replaceExistingPlayer: Boolean = false) {
        val encoded = NavUriCodec.encode(uri)
        navController.navigate(PlayerRoute(encodedUri = encoded, startPosition = startPosition)) {
            if (replaceExistingPlayer) {
                popUpTo<PlayerRoute> { inclusive = true }
            }
            launchSingleTop = true
        }
    }

    fun openPdf(uri: String) {
        navController.navigate(PdfViewerRoute(encodedUri = NavUriCodec.encode(uri))) {
            launchSingleTop = true
        }
    }

    fun openShots(videoUri: String) {
        navController.navigate(VideoShotsRoute(encodedUri = NavUriCodec.encode(videoUri))) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            bottomBar = {
                if (!isFullScreenRoute && !useNavRail) {
                    AetherBottomBar(
                        selectedTab = selectedTab,
                        onTabSelected = ::navigateToTopTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isFullScreenRoute) Modifier else Modifier.padding(innerPadding))
            ) {
                if (!isFullScreenRoute && useNavRail) {
                    AetherNavigationRail(
                        selectedTab = selectedTab,
                        onTabSelected = ::navigateToTopTab
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            viewModel = videoViewModel,
                            onVideoClick = { uri, startPos -> openPlayer(uri, startPos) },
                            onPdfClick = ::openPdf,
                            onOpenShots = ::openShots,
                            onOpenSearch = { navigateToTopTab(AetherTopTab.LIBRARY) }
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = videoViewModel,
                            onSubjectClick = { subject ->
                                navController.navigate(SubjectDetailRoute(subjectName = subject))
                            },
                            onSubjectsListClick = {
                                navController.navigate(SubjectsRoute)
                            },
                            onHistoryClick = {
                                navController.navigate(HistoryRoute)
                            },
                            onBookmarksClick = {
                                navController.navigate(BookmarksRoute)
                            },
                            onVideoClick = { uri, startPos -> openPlayer(uri, startPos) },
                            onPdfClick = ::openPdf
                        )
                    }

                    composable<SubjectsRoute> {
                        SubjectListScreen(
                            viewModel = videoViewModel,
                            onSubjectClick = { subject ->
                                navController.navigate(SubjectDetailRoute(subjectName = subject))
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<SubjectDetailRoute> { entry ->
                        val route = entry.toRoute<SubjectDetailRoute>()
                        SubjectDetailScreen(
                            subjectName = route.subjectName,
                            viewModel = videoViewModel,
                            onVideoClick = { uri, startPos -> openPlayer(uri, startPos) },
                            onPdfClick = ::openPdf,
                            onOpenShots = ::openShots,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            viewModel = videoViewModel,
                            onVideoClick = { uri, startPos -> openPlayer(uri, startPos) },
                            onOpenShots = ::openShots,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<BookmarksRoute> {
                        BookmarksScreen(
                            viewModel = videoViewModel,
                            onOpenShots = ::openShots,
                            onJumpToTimestamp = { uri, ts -> openPlayer(uri, ts) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<PdfViewerRoute> { entry ->
                        val route = entry.toRoute<PdfViewerRoute>()
                        val decoded = NavUriCodec.decode(route.encodedUri)
                        if (decoded == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            PdfViewerScreen(
                                pdfUri = decoded,
                                viewModel = videoViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    composable<PlayerRoute>(
                        deepLinks = listOf(
                            navDeepLink<PlayerRoute>(basePath = "aether://player")
                        )
                    ) { entry ->
                        val route = entry.toRoute<PlayerRoute>()
                        val decoded = NavUriCodec.decode(route.encodedUri)
                        if (decoded == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            PlayerScreen(
                                videoUri = decoded,
                                startPosition = route.startPosition,
                                videoViewModel = videoViewModel,
                                onOpenShots = ::openShots,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    composable<VideoShotsRoute> { entry ->
                        val route = entry.toRoute<VideoShotsRoute>()
                        val decoded = NavUriCodec.decode(route.encodedUri)
                        if (decoded == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            VideoShotsScreen(
                                videoUri = decoded,
                                viewModel = videoViewModel,
                                onJumpToTimestamp = { ts ->
                                    openPlayer(decoded, ts, replaceExistingPlayer = true)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    composable<SettingsRoute> {
                        SettingsScreen()
                    }
                }
            }
        }
    }
}
