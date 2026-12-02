package com.gitflow.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.androidx.compose.koinViewModel
import androidx.navigation.NavController
import com.gitflow.android.R
import com.gitflow.android.data.models.ConflictInfo
import com.gitflow.android.data.models.RepoOperationState
import com.gitflow.android.ui.config.GraphConfig
import com.gitflow.android.ui.components.CloneProgressOverlay
import com.gitflow.android.ui.components.dialogs.BranchManagementDialog
import com.gitflow.android.ui.components.dialogs.ConfirmActionDialog
import com.gitflow.android.ui.notifications.NotificationsScreen
import com.gitflow.android.ui.screens.main.ChangesScreen
import com.gitflow.android.ui.screens.main.RepositoryListScreen
import com.gitflow.android.ui.screens.main.SettingsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(navController: NavController) {
    val viewModel: MainViewModel = koinViewModel()

    val selectedTab by viewModel.selectedTab.collectAsState()
    val snapshot by viewModel.snapshot.collectAsState()
    val selectedRepository = snapshot?.repository
    val selectedGraphPreset by viewModel.selectedGraphPreset.collectAsState()
    val selectedColorTheme by viewModel.selectedColorTheme.collectAsState()
    val selectedDarkMode by viewModel.selectedDarkMode.collectAsState()
    val isRestoringSession by viewModel.isRestoringSession.collectAsState()
    val repositories by viewModel.repositoriesFlow.collectAsState(initial = emptyList())
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val unreadNotifications by viewModel.unreadNotifications.collectAsState()

    var showBranchDialog by remember { mutableStateOf(false) }

    val pendingPullCount = snapshot?.pendingPullCommits ?: 0
    val pendingPushCount = selectedRepository?.pendingPushCommits ?: 0
    val conflictInfo = snapshot?.conflictInfo ?: ConflictInfo()
    val operationState = conflictInfo.operation
    val conflictPaths = conflictInfo.conflictPaths
    val inConflict = operationState != RepoOperationState.NONE
    var showConflictInfo by remember { mutableStateOf(false) }
    var showAbortConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != MainTab.REPOSITORIES) {
        viewModel.selectTab(MainTab.REPOSITORIES)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = 48.dp,
                title = {
                    selectedRepository?.let { repo ->
                        if (inConflict) {
                            // Conflict mode: red header, tap anywhere on the title for details.
                            Row(
                                modifier = Modifier.clickable { showConflictInfo = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = conflictHeaderText(operationState, conflictPaths.size),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // The branch matters more than the repository name, so the name shrinks first.
                                Text(
                                    text = repo.name,
                                    fontSize = 18.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = "  •  ",
                                    fontSize = 18.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val syncCounters = listOfNotNull(
                                    "↓$pendingPullCount".takeIf { pendingPullCount > 0 },
                                    "↑$pendingPushCount".takeIf { pendingPushCount > 0 }
                                )
                                if (syncCounters.isNotEmpty()) {
                                    Text(
                                        text = syncCounters.joinToString(" ") + " ",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = repo.currentBranch,
                                    fontSize = 18.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                actions = {
                    selectedRepository?.let {
                        if (inConflict) {
                            // Rebase can be continued (once resolved); both can be aborted.
                            if (operationState == RepoOperationState.REBASING) {
                                IconButton(onClick = {
                                    if (conflictPaths.isEmpty()) viewModel.continueRebase() else showConflictInfo = true
                                }) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.main_conflict_continue),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            IconButton(onClick = { showAbortConfirm = true }) {
                                Icon(
                                    Icons.Default.Cancel,
                                    contentDescription = stringResource(R.string.main_conflict_abort),
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        } else {
                            IconButton(onClick = { showBranchDialog = true }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.CallSplit,
                                    contentDescription = stringResource(R.string.branches_title)
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (inConflict) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = if (inConflict) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = if (inConflict) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Folder, contentDescription = stringResource(R.string.main_screen_tab_repos)) },
                    label = { Text(stringResource(R.string.main_screen_tab_repos)) },
                    selected = selectedTab == MainTab.REPOSITORIES,
                    onClick = { viewModel.selectTab(MainTab.REPOSITORIES) }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.AccountTree, contentDescription = stringResource(R.string.main_screen_tab_graph)) },
                    label = { Text(stringResource(R.string.main_screen_tab_graph)) },
                    selected = selectedTab == MainTab.GRAPH,
                    onClick = { viewModel.selectTab(MainTab.GRAPH) }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.main_screen_tab_changes)) },
                    label = { Text(stringResource(R.string.main_screen_tab_changes)) },
                    selected = selectedTab == MainTab.CHANGES,
                    onClick = { viewModel.selectTab(MainTab.CHANGES) }
                )
                NavigationBarItem(
                    icon = {
                        BadgedBox(badge = {
                            if (unreadNotifications > 0) Badge { Text(if (unreadNotifications > 99) "99+" else unreadNotifications.toString()) }
                        }) {
                            Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.notifications_tab))
                        }
                    },
                    label = { Text(stringResource(R.string.notifications_tab)) },
                    selected = selectedTab == MainTab.NOTIFICATIONS,
                    onClick = { viewModel.selectTab(MainTab.NOTIFICATIONS) }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.main_screen_tab_settings)) },
                    label = { Text(stringResource(R.string.main_screen_tab_settings)) },
                    selected = selectedTab == MainTab.SETTINGS,
                    onClick = { viewModel.selectTab(MainTab.SETTINGS) }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (isRestoringSession) {
                // Ждём восстановления сессии — ничего не показываем чтобы избежать мигания
                return@Box
            }
            when (selectedTab) {
                MainTab.REPOSITORIES -> RepositoryListScreen(
                    repositories = repositories,
                    selectedRepositoryId = selectedRepository?.id,
                    onRepositorySelected = { viewModel.selectRepository(it) },
                    isRefreshing = isRefreshing,
                    onRefresh = { viewModel.refreshRepositories() },
                    navController = navController
                )
                MainTab.GRAPH -> {
                    EnhancedGraphView(
                        repository = selectedRepository,
                        config = getGraphConfig(selectedGraphPreset),
                        conflictHashes = setOfNotNull(conflictInfo.sourceHash, conflictInfo.targetHash)
                    )
                }
                MainTab.CHANGES -> ChangesScreen(
                    repository = selectedRepository,
                    onGoToSettings = { viewModel.selectTab(MainTab.SETTINGS) }
                )
                MainTab.NOTIFICATIONS -> NotificationsScreen(
                    onOpenAccounts = { navController.navigate("auth") }
                )
                MainTab.SETTINGS -> SettingsScreen(
                    selectedGraphPreset = selectedGraphPreset,
                    onGraphPresetChanged = { viewModel.changeGraphPreset(it) },
                    selectedColorTheme = selectedColorTheme,
                    onColorThemeChanged = { viewModel.changeColorTheme(it) },
                    selectedDarkMode = selectedDarkMode,
                    onDarkModeChanged = { viewModel.changeDarkMode(it) },
                    navController = navController
                )
            }

            CloneProgressOverlay(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
            )
        }
    }

    // Branch Management Dialog
    if (showBranchDialog) {
        selectedRepository?.let { repo ->
            BranchManagementDialog(
                repository = repo,
                currentBranch = repo.currentBranch,
                onDismiss = { showBranchDialog = false }
            )
        }
    }

    if (showAbortConfirm && inConflict) {
        val isRebase = operationState == RepoOperationState.REBASING
        ConfirmActionDialog(
            title = stringResource(if (isRebase) R.string.main_conflict_abort_rebase_title else R.string.main_conflict_abort_merge_title),
            message = stringResource(R.string.main_conflict_abort_message),
            confirmLabel = stringResource(R.string.main_conflict_abort_confirm),
            onConfirm = {
                showAbortConfirm = false
                viewModel.abortMergeOrRebase()
            },
            onDismiss = { showAbortConfirm = false }
        )
    }

    if (showConflictInfo) {
        ConflictInfoDialog(
            info = conflictInfo,
            onOpenChanges = {
                showConflictInfo = false
                viewModel.selectTab(MainTab.CHANGES)
            },
            onDismiss = { showConflictInfo = false }
        )
    }
}

@Composable
private fun conflictHeaderText(state: RepoOperationState, conflictCount: Int): String = when {
    state == RepoOperationState.REBASING && conflictCount == 0 -> stringResource(R.string.main_conflict_rebase_ready)
    state == RepoOperationState.REBASING -> stringResource(R.string.main_conflict_rebase, conflictCount)
    conflictCount == 0 -> stringResource(R.string.main_conflict_merge_ready)
    else -> stringResource(R.string.main_conflict_merge, conflictCount)
}

@Composable
private fun ConflictInfoDialog(
    info: ConflictInfo,
    onOpenChanges: () -> Unit,
    onDismiss: () -> Unit
) {
    val source = info.sourceLabel ?: "?"
    val target = info.targetLabel ?: "?"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.main_conflict_info_title)) },
        text = {
            Column {
                // "what into what": e.g. "feature → main" (merge) or "feature → onto abc1234" (rebase).
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                if (info.operation == RepoOperationState.REBASING) R.string.main_conflict_info_rebase_flow
                                else R.string.main_conflict_info_merge_flow,
                                source, target
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (info.conflictPaths.isEmpty()) {
                    Text(
                        stringResource(
                            if (info.operation == RepoOperationState.REBASING) R.string.main_conflict_info_ready_rebase
                            else R.string.main_conflict_info_ready_merge
                        )
                    )
                } else {
                    Text(stringResource(R.string.main_conflict_info_resolve_hint))
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(info.conflictPaths) { path ->
                            Text(
                                text = path,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpenChanges) {
                Text(stringResource(R.string.main_conflict_info_open_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.commit_detail_close))
            }
        }
    )
}

// Helper function to get graph config
fun getGraphConfig(preset: String): GraphConfig {
    return when (preset) {
        "Compact" -> GraphConfig.Compact
        "Large" -> GraphConfig.Large
        "Wide" -> GraphConfig.Wide
        else -> GraphConfig.Default
    }
}
