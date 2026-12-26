package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.model.RepositoryRole
import com.example.features.categories.CategoriesScreen
import com.example.features.github.GitHubSyncScreen
import com.example.features.home.HomeScreen
import com.example.features.import_export.ImportExportScreen
import com.example.features.library.LibraryScreen
import com.example.features.settings.SettingsScreen
import com.example.features.skill_builder.SkillStudioScreen
import com.example.features.skill_guide.SkillGuideScreen
import com.example.features.skill_viewer.SkillDetailScreen
import com.example.features.sync.SyncLogScreen
import com.example.features.updates.AppUpdatesScreen
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.BurntBrownContainer
import com.example.ui.theme.RSillkTheme
import kotlinx.coroutines.launch

private object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val CATEGORIES = "categories"
    const val CREATE_SKILL = "skill_builder/new"
    const val EDIT_SKILL = "skill_builder/{skillId}"
    const val SKILL_DETAIL = "skill_viewer/{skillId}"
    const val IMPORT_EXPORT = "import_export"
    const val GITHUB = "github"
    const val GUIDE = "guide"
    const val LOGS = "logs"
    const val UPDATES = "updates"
    const val SETTINGS = "settings"
}

private data class DrawerEntry(
    val route: String,
    val labelAr: String,
    val labelEn: String,
    val icon: ImageVector
)

private val drawerEntries = listOf(
    DrawerEntry(Routes.HOME, "الرئيسية", "Home", Icons.Rounded.Home),
    DrawerEntry(Routes.LIBRARY, "المكتبة", "Library", Icons.Rounded.FolderCopy),
    DrawerEntry(Routes.CATEGORIES, "التصنيفات", "Categories", Icons.Rounded.Category),
    DrawerEntry(Routes.CREATE_SKILL, "إنشاء مهارة", "Create Skill", Icons.Rounded.AddCircleOutline),
    DrawerEntry(Routes.IMPORT_EXPORT, "الاستيراد والتصدير", "Import & Export", Icons.Rounded.ImportExport),
    DrawerEntry(Routes.GITHUB, "GitHub Sync", "GitHub Sync", Icons.Rounded.CloudSync),
    DrawerEntry(Routes.GUIDE, "الدليل", "Authoring Guide", Icons.Rounded.MenuBook),
    DrawerEntry(Routes.LOGS, "سجل العمليات", "Activity Log", Icons.Rounded.History),
    DrawerEntry(Routes.UPDATES, "تحديثات التطبيق", "App Updates", Icons.Rounded.SystemUpdate),
    DrawerEntry(Routes.SETTINGS, "الإعدادات", "Settings", Icons.Rounded.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            RSillkTheme(isRtl = settings.language.isRtl) {
                RSillkRootApp(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RSillkRootApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME

    val settings by viewModel.settings.collectAsState()
    val skills by viewModel.skills.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val repositories by viewModel.repositories.collectAsState()
    val syncOps by viewModel.syncOperations.collectAsState()
    val conflicts by viewModel.conflicts.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val latestRelease by viewModel.latestRelease.collectAsState()
    val isArabic = settings.language.isRtl

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var libraryInitialCat by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.Error -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    val isSubScreen = currentRoute.startsWith("skill_viewer/") || currentRoute == Routes.EDIT_SKILL
    val screenTitle = when {
        currentRoute == Routes.HOME -> "R-Sillk"
        currentRoute == Routes.LIBRARY -> if (isArabic) "المكتبة" else "Library"
        currentRoute == Routes.CATEGORIES -> if (isArabic) "التصنيفات" else "Categories"
        currentRoute == Routes.CREATE_SKILL -> if (isArabic) "إنشاء مهارة جديدة" else "New Skill"
        currentRoute == Routes.EDIT_SKILL -> if (isArabic) "استوديو المهارات" else "Skill Studio"
        currentRoute.startsWith("skill_viewer/") -> if (isArabic) "تفاصيل المهارة" else "Skill Details"
        currentRoute == Routes.IMPORT_EXPORT -> if (isArabic) "الاستيراد والتصدير" else "Import & Export"
        currentRoute == Routes.GITHUB -> "GitHub Sync"
        currentRoute == Routes.GUIDE -> if (isArabic) "دليل إنشاء المهارات" else "Authoring Guide"
        currentRoute == Routes.LOGS -> if (isArabic) "سجل العمليات" else "Sync Log"
        currentRoute == Routes.UPDATES -> if (isArabic) "تحديثات التطبيق" else "App Updates"
        currentRoute == Routes.SETTINGS -> if (isArabic) "الإعدادات" else "Settings"
        else -> "R-Sillk"
    }

    fun navigateTop(route: String) {
        if (route == Routes.LIBRARY) libraryInitialCat = null
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = route != Routes.CREATE_SKILL
        }
    }

    val drawerItemsContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            Text(
                text = "R-Sillk",
                style = MaterialTheme.typography.headlineMedium,
                color = BurntBrown,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Text(
                text = if (isArabic) "مكتبة مهارات الذكاء الاصطناعي" else "AI Agent Skills Library",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(8.dp))
            drawerEntries.forEach { entry ->
                NavigationDrawerItem(
                    label = { Text(if (isArabic) entry.labelAr else entry.labelEn) },
                    icon = { Icon(entry.icon, contentDescription = null) },
                    selected = currentRoute == entry.route,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navigateTop(entry.route)
                    },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = BurntBrownContainer,
                        selectedIconColor = BurntBrown,
                        selectedTextColor = BurntBrown
                    ),
                    modifier = Modifier.testTag("nav_${entry.route.replace('/', '_')}")
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val usePermanentDrawer = maxWidth >= 840.dp

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = { Text(screenTitle, fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            if (isSubScreen) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = if (isArabic) "رجوع" else "Back"
                                    )
                                }
                            } else if (!usePermanentDrawer) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Menu,
                                        contentDescription = if (isArabic) "القائمة" else "Menu"
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                            navigationIconContentColor = BurntBrown
                        )
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                skills = skills,
                                categories = categories,
                                repositories = repositories,
                                conflicts = conflicts,
                                latestRelease = latestRelease,
                                currentVersionCode = viewModel.repository.updateManager.currentVersionCode(),
                                isArabic = isArabic,
                                onCreateSkill = { navigateTop(Routes.CREATE_SKILL) },
                                onOpenImport = { navigateTop(Routes.IMPORT_EXPORT) },
                                onOpenLibrary = { navigateTop(Routes.LIBRARY) },
                                onOpenCategories = { navigateTop(Routes.CATEGORIES) },
                                onOpenGitHub = { navigateTop(Routes.GITHUB) },
                                onOpenUpdates = { navigateTop(Routes.UPDATES) },
                                onOpenGuide = { navigateTop(Routes.GUIDE) },
                                onOpenSkill = { id -> navController.navigate("skill_viewer/$id") }
                            )
                        }
                        composable(Routes.LIBRARY) {
                            LibraryScreen(
                                skills = skills,
                                categories = categories,
                                isArabic = isArabic,
                                initialCategoryId = libraryInitialCat,
                                onCreateSkill = { navigateTop(Routes.CREATE_SKILL) },
                                onOpenSkill = { id -> navController.navigate("skill_viewer/$id") },
                                onToggleFavorite = { id, fav -> viewModel.toggleFavorite(id, fav) }
                            )
                        }
                        composable(Routes.CATEGORIES) {
                            CategoriesScreen(
                                categories = categories,
                                skills = skills,
                                isArabic = isArabic,
                                onSaveCategory = { viewModel.saveCategory(it) },
                                onDeleteCategory = { viewModel.deleteCategory(it) },
                                onReorderCategories = { viewModel.reorderCategories(it) },
                                onOpenCategoryInLibrary = { catId ->
                                    libraryInitialCat = catId
                                    navController.navigate(Routes.LIBRARY)
                                }
                            )
                        }
                        composable(Routes.CREATE_SKILL) {
                            SkillStudioScreen(
                                skillId = null,
                                viewModel = viewModel,
                                categories = categories,
                                isArabic = isArabic,
                                onSavedAndBack = { savedId ->
                                    navController.navigate("skill_viewer/$savedId") {
                                        popUpTo(Routes.HOME)
                                    }
                                }
                            )
                        }
                        composable(
                            Routes.EDIT_SKILL,
                            arguments = listOf(navArgument("skillId") { type = NavType.StringType })
                        ) { entry ->
                            val skillId = entry.arguments?.getString("skillId")
                            SkillStudioScreen(
                                skillId = skillId,
                                viewModel = viewModel,
                                categories = categories,
                                isArabic = isArabic,
                                onSavedAndBack = { _ -> navController.popBackStack() }
                            )
                        }
                        composable(
                            Routes.SKILL_DETAIL,
                            arguments = listOf(navArgument("skillId") { type = NavType.StringType })
                        ) { entry ->
                            val skillId = entry.arguments?.getString("skillId") ?: return@composable
                            SkillDetailScreen(
                                skillId = skillId,
                                viewModel = viewModel,
                                categories = categories,
                                isArabic = isArabic,
                                onEdit = { navController.navigate("skill_builder/$skillId") },
                                onDeleted = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.IMPORT_EXPORT) {
                            ImportExportScreen(
                                viewModel = viewModel,
                                skills = skills,
                                categories = categories,
                                isArabic = isArabic
                            )
                        }
                        composable(Routes.GITHUB) {
                            GitHubSyncScreen(
                                viewModel = viewModel,
                                repositories = repositories,
                                skills = skills,
                                categories = categories,
                                conflicts = conflicts,
                                isArabic = isArabic
                            )
                        }
                        composable(Routes.GUIDE) {
                            SkillGuideScreen(viewModel = viewModel, isArabic = isArabic)
                        }
                        composable(Routes.LOGS) {
                            SyncLogScreen(
                                operations = syncOps,
                                logs = logs,
                                isArabic = isArabic,
                                onClearLogs = { viewModel.clearLogs() }
                            )
                        }
                        composable(Routes.UPDATES) {
                            AppUpdatesScreen(
                                viewModel = viewModel,
                                appRepo = repositories.firstOrNull { it.role == RepositoryRole.APP_RELEASE_ONLY },
                                isArabic = isArabic
                            )
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                settings = settings,
                                repositories = repositories,
                                onOpenGitHub = { navigateTop(Routes.GITHUB) },
                                onOpenUpdates = { navigateTop(Routes.UPDATES) }
                            )
                        }
                    }
                }
            }
        }

        if (usePermanentDrawer) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(264.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerItemsContent()
                    }
                }
            ) {
                mainScaffold()
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerItemsContent()
                    }
                }
            ) {
                mainScaffold()
            }
        }
    }
}
