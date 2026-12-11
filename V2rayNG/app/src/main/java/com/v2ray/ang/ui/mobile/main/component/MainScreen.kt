package net.ragiljarvis.lara.ui.mobile.main.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.ragiljarvis.lara.AppConfig
import net.ragiljarvis.lara.R
import net.ragiljarvis.lara.dto.UserGroupItem
import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.ui.mobile.compose.ConfirmDialog
import net.ragiljarvis.lara.ui.mobile.compose.InputDialog
import net.ragiljarvis.lara.ui.mobile.compose.InputField
import net.ragiljarvis.lara.ui.mobile.compose.ItemDivider
import net.ragiljarvis.lara.ui.mobile.compose.LocalDarkTheme
import net.ragiljarvis.lara.ui.mobile.compose.QRCodeDialog
import net.ragiljarvis.lara.ui.mobile.compose.SelectListDialog
import net.ragiljarvis.lara.ui.mobile.compose.SubscriptionUpdateDialog
import net.ragiljarvis.lara.ui.mobile.main.MainAction
import net.ragiljarvis.lara.ui.mobile.main.MainUiState
import net.ragiljarvis.lara.ui.mobile.main.ProtocolFilterOption
import net.ragiljarvis.lara.ui.mobile.main.component.ServerGroupUiState
import net.ragiljarvis.lara.vm.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun MainScreen(
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val groups = uiState.groups
    val isLoading by mainViewModel.isLoading.collectAsStateWithLifecycle()
    val isRunning = uiState.isRunning
    val displayText = mainViewModel.formatStatus(uiState.status)
    val selectedGuid = uiState.selectedGuid
    val doubleColumnDisplay = uiState.doubleColumnDisplay
    val confirmRemove = uiState.confirmRemove
    val shareQRCodeBitmap = uiState.shareQRCodeBitmap

    val isDarkTheme = LocalDarkTheme.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val searchQuery = uiState.searchQuery
    var showDelAllConfirm by remember { mutableStateOf(false) }
    var showDelDuplicateConfirm by remember { mutableStateOf(false) }
    var showDelInvalidConfirm by remember { mutableStateOf(false) }
    var showSubscriptionUpdateDialog by remember { mutableStateOf(false) }
    var showRemoveConfirm by rememberSaveable(stateSaver = ServerDeleteTarget.Saver) {
        mutableStateOf<ServerDeleteTarget?>(null)
    }

    var shareTarget by remember { mutableStateOf<Triple<String, ProfileItem, Boolean>?>(null) }
    val removeServer: (String, String) -> Unit = { guid, profileName ->
        if (confirmRemove) {
            showRemoveConfirm = ServerDeleteTarget(guid, profileName)
        } else {
            onAction(MainAction.RemoveServer(guid))
        }
    }

    // Height of the floating connection bar, so the sections scroll clear of it.
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }

    // ----- User-group CRUD + move/clone dialog state (UI-local) -----
    var groupCreateParentId by remember { mutableStateOf<String?>(null) }
    var groupRenameTarget by remember { mutableStateOf<UserGroupItem?>(null) }
    var groupDeleteTarget by remember { mutableStateOf<UserGroupItem?>(null) }
    var groupPickerRequest by remember { mutableStateOf<GroupPickerRequest?>(null) }
    var groupNameInput by remember { mutableStateOf("") }

    val openGroupPicker: (String, String, Boolean) -> Unit = { serverGuid, currentGroupId, isClone ->
        groupPickerRequest = GroupPickerRequest(serverGuid, currentGroupId, isClone)
    }

    MainDialogs(
        showDelAllConfirm = showDelAllConfirm,
        onDismissDelAll = { showDelAllConfirm = false },
        onConfirmDelAll = { showDelAllConfirm = false; onAction(MainAction.RemoveAllServers) },
        showDelDuplicateConfirm = showDelDuplicateConfirm,
        onDismissDelDuplicate = { showDelDuplicateConfirm = false },
        onConfirmDelDuplicate = { showDelDuplicateConfirm = false; onAction(MainAction.RemoveDuplicateServers) },
        showDelInvalidConfirm = showDelInvalidConfirm,
        onDismissDelInvalid = { showDelInvalidConfirm = false },
        onConfirmDelInvalid = { showDelInvalidConfirm = false; onAction(MainAction.RemoveInvalidServers) },
        showRemoveConfirm = showRemoveConfirm,
        onDismissRemove = { showRemoveConfirm = null },
        onConfirmRemove = { guid -> showRemoveConfirm = null; onAction(MainAction.RemoveServer(guid)) }
    )

    if (shareTarget != null) {
        val (guid, profile, more) = shareTarget!!
        ShareMethodDialog(
            guid = guid,
            profile = profile,
            more = more,
            onDismiss = { shareTarget = null },
            onAction = onAction,
            onRemove = removeServer,
            onPickTargetGroup = { serverGuid, isClone ->
                shareTarget = null
                openGroupPicker(serverGuid, groupOwnerGroupId(groups, serverGuid), isClone)
            },
        )
    }
    if (shareQRCodeBitmap != null) {
        QRCodeDialog(bitmap = shareQRCodeBitmap, onDismiss = { onAction(MainAction.DismissQRCodeDialog) })
    }
    if (showSubscriptionUpdateDialog) {
        SubscriptionUpdateDialog(
            onLoadingStateChanged = { loading -> mainViewModel.setLoading(loading) },
            onUpdated = {
                onAction(MainAction.RefreshGroups)
                mainViewModel.refreshSelectedGuid()
            },
            onDismiss = { showSubscriptionUpdateDialog = false }
        )
    }

    // ----- Group name dialog (create / rename / add sub-group) -----
    val isRenameDialog = groupRenameTarget != null
    if (groupCreateParentId != null || groupRenameTarget != null) {
        val title = stringResource(
            if (isRenameDialog) R.string.title_rename_group else R.string.title_create_group
        )
        InputDialog(
            title = title,
            fields = listOf(InputField(label = stringResource(R.string.title_group_name), value = groupNameInput)),
            onFieldChange = { _, value -> groupNameInput = value },
            confirmText = stringResource(R.string.action_ok),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                val name = groupNameInput.trim()
                if (name.isNotEmpty()) {
                    if (isRenameDialog) {
                        onAction(MainAction.RenameGroup(groupRenameTarget!!.id, name))
                    } else {
                        onAction(MainAction.CreateGroup(name, groupCreateParentId ?: ""))
                    }
                }
                groupCreateParentId = null
                groupRenameTarget = null
                groupNameInput = ""
            },
            onDismiss = {
                groupCreateParentId = null
                groupRenameTarget = null
                groupNameInput = ""
            },
        )
    }

    // ----- Delete group confirmation -----
    if (groupDeleteTarget != null) {
        ConfirmDialog(
            title = stringResource(R.string.title_delete_group),
            message = stringResource(R.string.confirm_delete_group),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                onAction(MainAction.DeleteGroup(groupDeleteTarget!!.id))
                groupDeleteTarget = null
            },
            onDismiss = { groupDeleteTarget = null },
        )
    }

    // ----- Move / clone server to a target group -----
    groupPickerRequest?.let { request ->
        val candidates = groups
            .filter { it.id != AppConfig.DEFAULT_GROUP_ID && it.id != request.currentGroupId }
            .sortedBy { it.name.lowercase() }
        SelectListDialog(
            options = candidates,
            optionText = { it.name },
            title = stringResource(
                if (request.isClone) R.string.title_clone_to_group else R.string.title_move_to_group
            ),
            onSelected = { target ->
                if (request.isClone) {
                    onAction(MainAction.CloneServerToGroup(request.serverGuid, target.id))
                } else {
                    onAction(MainAction.MoveServerToGroup(request.serverGuid, target.id))
                }
                groupPickerRequest = null
            },
            onDismiss = { groupPickerRequest = null },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            MainDrawerContent(
                drawerState = drawerState,
                onNavigate = { route ->
                    scope.launch { drawerState.close() }
                    onNavigate(route)
                }
            )
        }
    ) {
        Scaffold(
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
            topBar = {
                MainTopBar(
                    isLoading = isLoading,
                    showSearch = showSearch,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { onAction(MainAction.Search(it)) },
                    onSearchClose = {
                        onAction(MainAction.Search(""))
                        showSearch = false
                    },
                    onSearchToggle = { show: Boolean -> showSearch = show },
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onAction = onAction,
                    onMoreMenuAction = { action ->
                        when (action) {
                            MainMoreMenuAction.CreateGroup -> {
                                groupNameInput = ""
                                groupCreateParentId = ""
                            }
                            MainMoreMenuAction.RestartService -> onAction(MainAction.RestartService)
                            MainMoreMenuAction.DeleteAll -> showDelAllConfirm = true
                            MainMoreMenuAction.DeleteDuplicate -> showDelDuplicateConfirm = true
                            MainMoreMenuAction.DeleteInvalid -> showDelInvalidConfirm = true
                            MainMoreMenuAction.ExportAll -> onAction(MainAction.ExportAll)
                            MainMoreMenuAction.LocateSelected -> onAction(MainAction.LocateSelectedServer)
                            MainMoreMenuAction.SortByTestResults -> onAction(MainAction.SortByTestResults)
                            MainMoreMenuAction.TestAll -> onAction(MainAction.TestAllServers)
                            MainMoreMenuAction.TestAllRealPing -> onAction(MainAction.TestRealAllServers)
                            MainMoreMenuAction.UpdateSubscriptions -> onAction(MainAction.UpdateSubscriptions)
                            MainMoreMenuAction.UpdateSubscriptionsMore -> showSubscriptionUpdateDialog = true
                        }
                    }
                )
            },
            floatingActionButton = {},
        ) { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val bottomBarHeight = with(LocalDensity.current) { bottomBarHeightPx.toDp() }

            Box(Modifier.fillMaxSize()) {
                GroupSectionList(
                    groups = groups,
                    mainViewModel = mainViewModel,
                    uiState = uiState,
                    searchQuery = searchQuery,
                    doubleColumnDisplay = doubleColumnDisplay,
                    selectedGuid = selectedGuid,
                    contentPadding = PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = bottomBarHeight + 8.dp,
                    ),
                    onSelectServer = { guid -> onAction(MainAction.SelectServer(guid)) },
                    onEditServer = { guid, profile -> onAction(MainAction.EditServer(guid, profile)) },
                    onShareServer = { guid, profile -> shareTarget = Triple(guid, profile, false) },
                    onMoreServer = { guid, profile -> shareTarget = Triple(guid, profile, true) },
                    onRemoveServer = removeServer,
                    onToggleCollapsed = { groupId -> onAction(MainAction.ToggleGroupCollapsed(groupId)) },
                    onPingAll = { groupId -> onAction(MainAction.PingAllInGroup(groupId)) },
                    onRenameGroup = { group ->
                        groupNameInput = group.name
                        groupRenameTarget = group
                    },
                    onDeleteGroup = { group -> groupDeleteTarget = group },
                    onAddSubgroup = { group ->
                        groupNameInput = ""
                        groupCreateParentId = group.id
                    },
                )
                MainBottomBar(
                    displayText = displayText,
                    isRunning = isRunning,
                    isDarkTheme = isDarkTheme,
                    onAction = onAction,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { bottomBarHeightPx = it.height }
                )
            }
        }
    }
}

/** Which group a server card lives in for move/clone defaulting. */
private fun groupOwnerGroupId(groups: List<UserGroupItem>, serverGuid: String): String {
    groups.forEach { group ->
        if (group.id != AppConfig.DEFAULT_GROUP_ID &&
            net.ragiljarvis.lara.handler.MmkvManager.decodeUserGroupServers(group.id).contains(serverGuid)
        ) return group.id
    }
    return AppConfig.DEFAULT_GROUP_ID
}

/** A pending move/clone of a server card into a user-chosen target group. */
private data class GroupPickerRequest(
    val serverGuid: String,
    val currentGroupId: String,
    val isClone: Boolean,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupSectionList(
    groups: List<UserGroupItem>,
    mainViewModel: MainViewModel,
    uiState: net.ragiljarvis.lara.ui.mobile.main.MainUiState,
    searchQuery: String,
    doubleColumnDisplay: Boolean,
    selectedGuid: String?,
    contentPadding: PaddingValues,
    onSelectServer: (String) -> Unit,
    onEditServer: (String, ProfileItem) -> Unit,
    onShareServer: (String, ProfileItem) -> Unit,
    onMoreServer: (String, ProfileItem) -> Unit,
    onRemoveServer: (String, String) -> Unit,
    onToggleCollapsed: (String) -> Unit,
    onPingAll: (String) -> Unit,
    onRenameGroup: (UserGroupItem) -> Unit,
    onDeleteGroup: (UserGroupItem) -> Unit,
    onAddSubgroup: (UserGroupItem) -> Unit,
) {
    val listState = rememberLazyListState()
    val protocolFilter = uiState.protocolFilter

    // Reorder only inside a user-managed, unfiltered container.
    val canReorder = protocolFilter == ProtocolFilterOption.All && searchQuery.isEmpty()
    val reorderState = if (canReorder) {
        rememberReorderableLazyListState(listState) { from, to ->
            val source = parseSectionKey(from.key) ?: return@rememberReorderableLazyListState
            val destination = parseSectionKey(to.key) ?: return@rememberReorderableLazyListState
            if (source.groupId != destination.groupId) return@rememberReorderableLazyListState
            mainViewModel.onAction(
                MainAction.MoveServer(source.groupId, source.serverGuid, destination.serverGuid)
            )
        }
    } else null

    // Observe every expanded group's rows so cards render under their own header.
    val groupStates = groups.associate { group ->
        group.id to mainViewModel.serverGroupState(group.id).collectAsStateWithLifecycle().value
    }

    val actions = remember(onSelectServer, onEditServer, onShareServer, onMoreServer, onRemoveServer) {
        ServerRowActions(
            select = onSelectServer,
            edit = onEditServer,
            share = onShareServer,
            more = onMoreServer,
            remove = onRemoveServer,
        )
    }

    val latestGroups by rememberUpdatedState(groups)
    val latestGroupStates by rememberUpdatedState(groupStates)
    val locateTarget = uiState.locateTarget
    val expandGroup = rememberUpdatedState(onToggleCollapsed)
    LaunchedEffect(locateTarget) {
        val target = locateTarget ?: return@LaunchedEffect
        val targetGroup = latestGroups.firstOrNull { it.id == target.groupId } ?: return@LaunchedEffect
        // A collapsed group renders no cards; expand it, then poll briefly while its rows load.
        if (targetGroup.collapsed) {
            expandGroup.value(target.groupId)
            var loaded = false
            repeat(20) {
                if (!loaded) {
                    delay(50)
                    loaded = latestGroupStates[target.groupId]?.rows?.any { it.guid == target.serverGuid } == true
                }
            }
            if (!loaded) return@LaunchedEffect
        }
        var cardIndex = -1
        repeat(20) {
            if (cardIndex < 0) {
                cardIndex = latestGroupStates[target.groupId]?.rows.orEmpty()
                    .indexOfFirst { it.guid == target.serverGuid }
                if (cardIndex < 0) delay(50)
            }
        }
        if (cardIndex < 0) return@LaunchedEffect
        val perRow = if (doubleColumnDisplay) 2 else 1
        // Walk the displayed tree: each expanded group adds one header plus ceil(rows / perRow) rows.
        var itemIndex = 0
        var targetHeaderIndex = 0
        latestGroups.forEach { group ->
            if (group.id == target.groupId) targetHeaderIndex = itemIndex
            itemIndex++ // this group's header
            if (!group.collapsed) {
                val rowCount = latestGroupStates[group.id]?.rows?.size ?: 0
                itemIndex += (rowCount + perRow - 1) / perRow
            }
        }
        val cardItemIndex = targetHeaderIndex + 1 + cardIndex / perRow
        val offset = if (cardItemIndex == 0) 0 else -listState.layoutInfo.viewportSize.height / 3
        listState.scrollToItem(cardItemIndex, offset)
        mainViewModel.onAction(MainAction.LocateHandled(target))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        stickyHeader(key = "protocol-filter") {
            ProtocolFilterRow(
                selected = protocolFilter,
                onSelect = { mainViewModel.onAction(MainAction.FilterProtocol(it)) },
            )
        }
        groups.filter { it.depth == 0 }.forEach { root ->
            groupSection(
                group = root,
                groups = groups,
                groupStates = groupStates,
                uiState = uiState,
                doubleColumnDisplay = doubleColumnDisplay,
                selectedGuid = selectedGuid,
                canReorder = canReorder,
                reorderState = reorderState,
                actions = actions,
                onSelectServer = onSelectServer,
                onToggleCollapsed = onToggleCollapsed,
                onPingAll = onPingAll,
                onRenameGroup = onRenameGroup,
                onDeleteGroup = onDeleteGroup,
                onAddSubgroup = onAddSubgroup,
            )
        }
        item(key = "section-list-footer") { Spacer(Modifier.width(1.dp)) }
    }
}

private data class SectionKey(val groupId: String, val serverGuid: String)

private fun parseSectionKey(key: Any?): SectionKey? {
    val raw = key as? String ?: return null
    val separator = raw.indexOf('|')
    if (separator <= 0) return null
    return SectionKey(raw.substring(0, separator), raw.substring(separator + 1))
}

private fun sectionKey(groupId: String, serverGuid: String) = "$groupId|$serverGuid"

/**
 * Renders one group node: its collapsible header, then (when expanded) its own cards followed by
 * any child groups recursively. Cards stay directly under their own header at every depth so they
 * are never hidden behind nested headers.
 *
 * Non-inline (it recurses into child groups) and takes the reorderable state as a
 * concrete ReorderableLazyListState? so ReorderableItem accepts it directly.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.groupSection(
    group: UserGroupItem,
    groups: List<UserGroupItem>,
    groupStates: Map<String, ServerGroupUiState>,
    uiState: MainUiState,
    doubleColumnDisplay: Boolean,
    selectedGuid: String?,
    canReorder: Boolean,
    reorderState: ReorderableLazyListState?,
    actions: ServerRowActions,
    onSelectServer: (String) -> Unit,
    onToggleCollapsed: (String) -> Unit,
    onPingAll: (String) -> Unit,
    onRenameGroup: (UserGroupItem) -> Unit,
    onDeleteGroup: (UserGroupItem) -> Unit,
    onAddSubgroup: (UserGroupItem) -> Unit,
) {
    val protocolFilter = uiState.protocolFilter
    item(key = "group-header-${group.id}", contentType = "group-header") {
        GroupSectionHeader(
            group = group,
            isTesting = uiState.isTesting,
            onToggleCollapsed = { onToggleCollapsed(group.id) },
            onPingAll = { onPingAll(group.id) },
            onEditGroup = { onRenameGroup(group) },
            onDeleteGroup = { onDeleteGroup(group) },
            onAddSubgroup = { onAddSubgroup(group) },
        )
    }
    if (group.collapsed) return

    val rows = groupStates[group.id]?.rows.orEmpty()
    val visibleRows = if (protocolFilter == ProtocolFilterOption.All) {
        rows
    } else {
        rows.filter { protocolFilter.matches(it.profile.configType) }
    }

    if (doubleColumnDisplay) {
        visibleRows.chunked(2).forEachIndexed { chunkIndex, chunk ->
            item(key = "grid-row-${group.id}-$chunkIndex", contentType = "server-grid-row") {
                Row(Modifier.fillMaxWidth()) {
                    chunk.forEach { row ->
                        Box(Modifier.weight(1f)) {
                            ServerListItem(
                                row = row,
                                isSelected = row.guid == selectedGuid,
                                doubleColumnDisplay = true,
                                actions = actions,
                            )
                        }
                    }
                    if (chunk.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else {
        visibleRows.forEach { row ->
            val key = sectionKey(group.id, row.guid)
            if (canReorder && reorderState != null && group.id != AppConfig.DEFAULT_GROUP_ID) {
                item(key = key, contentType = "server-row") {
                    ReorderableItem(reorderState, key = key) { _ ->
                        Column {
                            ServerListItem(
                                row = row,
                                isSelected = row.guid == selectedGuid,
                                doubleColumnDisplay = false,
                                actions = actions,
                            )
                            ItemDivider()
                        }
                    }
                }
            } else {
                item(key = key, contentType = "server-row") {
                    Column {
                        ServerListItem(
                            row = row,
                            isSelected = row.guid == selectedGuid,
                            doubleColumnDisplay = false,
                            actions = actions,
                        )
                        ItemDivider()
                    }
                }
            }
        }
    }

    groups
        .filter { it.parentId == group.id }
        .sortedBy { it.name.lowercase() }
        .forEach { child ->
            groupSection(
                group = child,
                groups = groups,
                groupStates = groupStates,
                uiState = uiState,
                doubleColumnDisplay = doubleColumnDisplay,
                selectedGuid = selectedGuid,
                canReorder = canReorder,
                reorderState = reorderState,
                actions = actions,
                onSelectServer = onSelectServer,
                onToggleCollapsed = onToggleCollapsed,
                onPingAll = onPingAll,
                onRenameGroup = onRenameGroup,
                onDeleteGroup = onDeleteGroup,
                onAddSubgroup = onAddSubgroup,
            )
        }
}

@Composable
private fun ProtocolFilterRow(
    selected: ProtocolFilterOption,
    onSelect: (ProtocolFilterOption) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                // NOTE: LazyRow is already horizontally scrollable. Wrapping it in
                // .horizontalScroll() imposes unbounded (infinite) max-width constraints,
                // which crashes with IllegalStateException. Do NOT add horizontalScroll here.
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            items(ProtocolFilterOption.entries.size) { index ->
                val option = ProtocolFilterOption.entries[index]
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(protocolFilterLabel(option)) },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

private fun protocolFilterLabel(option: ProtocolFilterOption): String = when (option) {
    ProtocolFilterOption.All -> "All"
    else -> option.name.lowercase().replaceFirstChar { it.uppercase() }
}
