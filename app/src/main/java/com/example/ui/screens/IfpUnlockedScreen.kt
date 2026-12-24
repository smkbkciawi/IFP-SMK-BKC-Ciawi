package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TeacherFolderDto
import com.example.data.TeacherMaterialItemDto
import com.example.data.TeacherMaterialManager
import com.example.data.UnlockSource
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.VersionTagBadge
import com.example.ui.components.timeAwareIndonesianGreeting
import com.example.ui.theme.CiawiRedContainer
import com.example.ui.theme.CiawiRedSecondary
import com.example.ui.theme.FileDocBlue
import com.example.ui.theme.FileDocBlueBg
import com.example.ui.theme.FileImgViolet
import com.example.ui.theme.FileImgVioletBg
import com.example.ui.theme.FileLinkSky
import com.example.ui.theme.FileLinkSkyBg
import com.example.ui.theme.FilePdfRed
import com.example.ui.theme.FilePdfRedBg
import com.example.ui.theme.FilePptAmber
import com.example.ui.theme.FilePptAmberBg
import com.example.ui.theme.FileVidRose
import com.example.ui.theme.FileVidRoseBg
import com.example.ui.theme.FileXlsIndigo
import com.example.ui.theme.FileXlsIndigoBg
import com.example.ui.theme.FileZipSlate
import com.example.ui.theme.FileZipSlateBg
import com.example.ui.theme.GoldOutlineSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.KencanaGoldContainer
import com.example.ui.theme.KencanaGoldOnContainer
import com.example.ui.theme.KencanaGoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalPrimaryBlue
import com.example.ui.theme.RoyalPrimaryContainer
import com.example.ui.theme.RoyalPrimaryOnContainer

private const val FILTER_ALL = "__ALL__"
private const val FILTER_RECENT = "__RECENT__"

@Composable
fun IfpUnlockedScreen(
    uiState: IfpGuardUiState,
    onLockNow: () -> Unit,
    onMinimizeToUseIfp: () -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onOpenAdmin: () -> Unit,
    onReopenUpdatePopup: () -> Unit = {},
    onRefreshTeacherMaterials: () -> Unit = {},
    onOpenTeacherMaterial: (TeacherMaterialItemDto) -> Unit = {},
    onSaveTeacherMaterialToIfp: (TeacherMaterialItemDto) -> Unit = {}
) {
    val greetingWord = remember(uiState.currentTimeMillis / 60_000L) {
        timeAwareIndonesianGreeting(uiState.currentTimeMillis)
    }
    val teacherName = uiState.config.activeTeacherName
        .takeIf { it.isNotBlank() }
        ?: "Bapak / Ibu Guru"
    val hasPersonalTeacher = uiState.config.activeTeacherId.isNotBlank()

    val sourceLabel = when (uiState.config.unlockSource) {
        UnlockSource.ONLINE_CASAOS -> "Token Guru Online"
        UnlockSource.OFFLINE_TOTP -> "Token Dinamis Offline"
        UnlockSource.TEACHER_TOKEN_OFFLINE -> "Token Guru Offline"
        UnlockSource.QR_SCAN -> "Scan QR Guru"
        UnlockSource.RFID_CARD -> "Kartu RFID 125 kHz"
        UnlockSource.ADMIN -> "Admin Sekolah"
    }
    val remainingText = if (uiState.sessionRemainingSeconds >= 0L) {
        formatDurationHms(uiState.sessionRemainingSeconds)
    } else {
        "Manual"
    }

    var selectedFolderFilter by rememberSaveable(uiState.config.activeTeacherId) { mutableStateOf(FILTER_ALL) }
    var searchQuery by rememberSaveable(uiState.config.activeTeacherId) { mutableStateOf("") }
    var isSidebarCollapsed by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = selectedFolderFilter != FILTER_ALL) {
        selectedFolderFilter = FILTER_ALL
    }

    val folders = remember(uiState.teacherFolders) {
        uiState.teacherFolders.ifEmpty { listOf(TeacherFolderDto(id = "f_umum", name = "Umum")) }
    }
    val folderNameMap = remember(folders) { folders.associate { it.id to it.name } }

    val filteredMaterials = remember(
        uiState.teacherMaterials,
        uiState.recentMaterialIds,
        selectedFolderFilter,
        searchQuery
    ) {
        val baseList = when (selectedFolderFilter) {
            FILTER_ALL -> uiState.teacherMaterials
            FILTER_RECENT -> {
                val byId = uiState.teacherMaterials.associateBy { it.id }
                uiState.recentMaterialIds.mapNotNull { byId[it] }
            }
            else -> uiState.teacherMaterials.filter { it.folderId == selectedFolderFilter }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) baseList else baseList.filter { item ->
            item.title.lowercase().contains(q) ||
                item.fileName.lowercase().contains(q) ||
                item.ext.lowercase().contains(q) ||
                (folderNameMap[item.folderId]?.lowercase()?.contains(q) == true)
        }
    }

    GlassBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showPermanentSidebar = maxWidth >= 820.dp

            if (showPermanentSidebar) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Responsive Auto-Sidebar (collapsible between 286dp and 78dp icon-rail)
                    BootstrapSidebar(
                        collapsed = isSidebarCollapsed,
                        onToggleCollapse = { isSidebarCollapsed = !isSidebarCollapsed },
                        greetingWord = greetingWord,
                        teacherName = teacherName,
                        roomName = uiState.config.roomName,
                        sourceLabel = sourceLabel,
                        remainingText = remainingText,
                        hasTimedSession = uiState.sessionRemainingSeconds >= 0L,
                        hasPersonalTeacher = hasPersonalTeacher,
                        folders = folders,
                        allMaterials = uiState.teacherMaterials,
                        recentCount = uiState.recentMaterialIds.count { rid ->
                            uiState.teacherMaterials.any { it.id == rid }
                        },
                        selectedFolderFilter = selectedFolderFilter,
                        onSelectFolderFilter = { selectedFolderFilter = it },
                        usedBytes = uiState.teacherStorageUsedBytes,
                        quotaBytes = uiState.teacherStorageQuotaBytes,
                        onExtendMinutes = onExtendMinutes,
                        onMinimizeToUseIfp = onMinimizeToUseIfp,
                        onOpenAdmin = onOpenAdmin,
                        onLockNow = onLockNow
                    )

                    // Right Bootstrap Cloud Workspace
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        MainWorkspaceTopBar(
                            uiState = uiState,
                            hasPersonalTeacher = hasPersonalTeacher,
                            selectedFolderTitle = resolveSelectedFolderTitle(selectedFolderFilter, folders),
                            itemCount = filteredMaterials.size,
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            onRefresh = onRefreshTeacherMaterials,
                            onReopenUpdatePopup = onReopenUpdatePopup
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (hasPersonalTeacher) {
                                MaterialsContentGrid(
                                    uiState = uiState,
                                    folders = folders,
                                    allMaterials = uiState.teacherMaterials,
                                    materials = filteredMaterials,
                                    folderNameMap = folderNameMap,
                                    selectedFolderFilter = selectedFolderFilter,
                                    searchQuery = searchQuery,
                                    onSelectFolder = { selectedFolderFilter = it },
                                    onRefresh = onRefreshTeacherMaterials,
                                    onOpenMaterial = onOpenTeacherMaterial,
                                    onSaveToIfp = onSaveTeacherMaterialToIfp
                                )
                            } else {
                                GenericSessionWorkspace(
                                    uiState = uiState,
                                    greetingWord = greetingWord,
                                    teacherName = teacherName,
                                    sourceLabel = sourceLabel,
                                    remainingText = remainingText,
                                    onExtendMinutes = onExtendMinutes,
                                    onMinimizeToUseIfp = onMinimizeToUseIfp,
                                    onLockNow = onLockNow
                                )
                            }
                        }
                    }
                }
            } else {
                // Compact / Portrait responsive layout with top Bootstrap bar + horizontal folder pills
                Column(modifier = Modifier.fillMaxSize()) {
                    CompactTopHeader(
                        uiState = uiState,
                        greetingWord = greetingWord,
                        teacherName = teacherName,
                        remainingText = remainingText,
                        onMinimizeToUseIfp = onMinimizeToUseIfp,
                        onOpenAdmin = onOpenAdmin,
                        onLockNow = onLockNow,
                        onReopenUpdatePopup = onReopenUpdatePopup
                    )

                    if (hasPersonalTeacher) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    placeholder = { Text("Cari materi mengajar...") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Search, contentDescription = null, tint = InkMuted)
                                    },
                                    trailingIcon = if (searchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Bersihkan pencarian")
                                            }
                                        }
                                    } else null,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White,
                                        focusedBorderColor = RoyalPrimaryBlue,
                                        unfocusedBorderColor = GoldOutlineSubtle
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("materials_search_input")
                                )
                                Surface(
                                    onClick = onRefreshTeacherMaterials,
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("materials_refresh_button")
                                ) {
                                    Box(
                                        modifier = Modifier.size(52.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Muat ulang materi",
                                            tint = RoyalPrimaryBlue
                                        )
                                    }
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedFolderFilter == FILTER_ALL,
                                        onClick = { selectedFolderFilter = FILTER_ALL },
                                        label = { Text("Semua (${uiState.teacherMaterials.size})") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = RoyalPrimaryContainer,
                                            selectedLabelColor = RoyalPrimaryOnContainer
                                        )
                                    )
                                }
                                item {
                                    val recCount = uiState.recentMaterialIds.count { rid ->
                                        uiState.teacherMaterials.any { it.id == rid }
                                    }
                                    FilterChip(
                                        selected = selectedFolderFilter == FILTER_RECENT,
                                        onClick = { selectedFolderFilter = FILTER_RECENT },
                                        label = { Text("Terakhir ($recCount)") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = KencanaGoldContainer,
                                            selectedLabelColor = KencanaGoldOnContainer
                                        )
                                    )
                                }
                                items(folders, key = { it.id }) { folder ->
                                    val cnt = uiState.teacherMaterials.count { it.folderId == folder.id }
                                    FilterChip(
                                        selected = selectedFolderFilter == folder.id,
                                        onClick = { selectedFolderFilter = folder.id },
                                        label = { Text("${folder.name} ($cnt)") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = RoyalPrimaryContainer,
                                            selectedLabelColor = RoyalPrimaryOnContainer
                                        )
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            MaterialsContentGrid(
                                uiState = uiState,
                                folders = folders,
                                allMaterials = uiState.teacherMaterials,
                                materials = filteredMaterials,
                                folderNameMap = folderNameMap,
                                selectedFolderFilter = selectedFolderFilter,
                                searchQuery = searchQuery,
                                onSelectFolder = { selectedFolderFilter = it },
                                onRefresh = onRefreshTeacherMaterials,
                                onOpenMaterial = onOpenTeacherMaterial,
                                onSaveToIfp = onSaveTeacherMaterialToIfp
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            GenericSessionWorkspace(
                                uiState = uiState,
                                greetingWord = greetingWord,
                                teacherName = teacherName,
                                sourceLabel = sourceLabel,
                                remainingText = remainingText,
                                onExtendMinutes = onExtendMinutes,
                                onMinimizeToUseIfp = onMinimizeToUseIfp,
                                onLockNow = onLockNow
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BootstrapSidebar(
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    greetingWord: String,
    teacherName: String,
    roomName: String,
    sourceLabel: String,
    remainingText: String,
    hasTimedSession: Boolean,
    hasPersonalTeacher: Boolean,
    folders: List<TeacherFolderDto>,
    allMaterials: List<TeacherMaterialItemDto>,
    recentCount: Int,
    selectedFolderFilter: String,
    onSelectFolderFilter: (String) -> Unit,
    usedBytes: Long,
    quotaBytes: Long,
    onExtendMinutes: (Int) -> Unit,
    onMinimizeToUseIfp: () -> Unit,
    onOpenAdmin: () -> Unit,
    onLockNow: () -> Unit
) {
    val sidebarWidth = if (collapsed) 82.dp else 292.dp
    val initials = remember(teacherName) {
        teacherName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "GR" }
    }

    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, GoldOutlineSubtle),
        modifier = Modifier
            .width(sidebarWidth)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (collapsed) 10.dp else 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Brand + Collapse Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!collapsed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                            contentDescription = stringResource(R.string.cd_school_logo),
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = "IFP SMK BKC",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = roomName,
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalPrimaryBlue,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sidebar_toggle_button")
                ) {
                    Icon(
                        imageVector = if (collapsed) Icons.Rounded.Menu else Icons.AutoMirrored.Rounded.MenuOpen,
                        contentDescription = if (collapsed) "Lebarkan sidebar" else "Perkecil sidebar",
                        tint = InkSecondary
                    )
                }
            }

            HorizontalDivider(color = GoldOutlineSubtle)

            // Teacher Profile Card
            if (collapsed) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .background(RoyalPrimaryContainer)
                        .border(1.dp, RoyalPrimaryBlue.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalPrimaryOnContainer
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFD),
                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(RoyalPrimaryBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$greetingWord,",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                                Text(
                                    text = teacherName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("unlocked_teacher_greeting")
                                )
                                Text(
                                    text = sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KencanaGoldPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Compact Session Timer Strip
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalPrimaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = RoyalPrimaryBlue,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (hasTimedSession) "Sisa Sesi" else "Mode Kunci",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RoyalPrimaryOnContainer
                                    )
                                }
                                Text(
                                    text = remainingText,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = RoyalPrimaryBlue
                                )
                            }
                        }

                        if (hasTimedSession) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onExtendMinutes(15) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("extend_15m_chip")
                                ) {
                                    Text("+15m", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { onExtendMinutes(30) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("extend_30m_chip")
                                ) {
                                    Text("+30m", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Scrollable Personal Folders Tree
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasPersonalTeacher) {
                    if (!collapsed) {
                        Text(
                            text = "FOLDER MATERI SAYA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = InkMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    SidebarFolderItem(
                        collapsed = collapsed,
                        selected = selectedFolderFilter == FILTER_ALL,
                        icon = Icons.Rounded.FolderOpen,
                        label = "Semua Materi",
                        count = allMaterials.size,
                        accentColor = RoyalPrimaryBlue,
                        onClick = { onSelectFolderFilter(FILTER_ALL) },
                        testTag = "sidebar_folder_all"
                    )

                    SidebarFolderItem(
                        collapsed = collapsed,
                        selected = selectedFolderFilter == FILTER_RECENT,
                        icon = Icons.Rounded.History,
                        label = "Terakhir Dibuka",
                        count = recentCount,
                        accentColor = KencanaGoldPrimary,
                        onClick = { onSelectFolderFilter(FILTER_RECENT) },
                        testTag = "sidebar_folder_recent"
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    folders.forEach { folder ->
                        val count = allMaterials.count { it.folderId == folder.id }
                        SidebarFolderItem(
                            collapsed = collapsed,
                            selected = selectedFolderFilter == folder.id,
                            icon = if (selectedFolderFilter == folder.id) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                            label = folder.name,
                            count = count,
                            accentColor = RoyalPrimaryBlue,
                            onClick = { onSelectFolderFilter(folder.id) },
                            testTag = "sidebar_folder_${folder.id}"
                        )
                    }

                    if (!collapsed) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val progress = (usedBytes.toFloat() / quotaBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFD),
                            border = BorderStroke(1.dp, GoldOutlineSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Kuota Cloud", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                    Text(
                                        "${TeacherMaterialManager.formatBytes(usedBytes)} / ${TeacherMaterialManager.formatBytes(quotaBytes)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = InkPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = if (progress > 0.85f) CiawiRedSecondary else RoyalPrimaryBlue,
                                    trackColor = GoldOutlineSubtle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = GoldOutlineSubtle)

            // Bottom Quick Action Controls (Desktop Hisense, Admin, Selesai & Kunci)
            if (collapsed) {
                IconButton(
                    onClick = onMinimizeToUseIfp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .minimumInteractiveComponentSize()
                        .testTag("use_ifp_screen_button")
                ) {
                    Icon(Icons.Rounded.DesktopWindows, contentDescription = "Buka Desktop Hisense", tint = RoyalPrimaryBlue)
                }
                IconButton(
                    onClick = onOpenAdmin,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .minimumInteractiveComponentSize()
                        .testTag("unlocked_admin_settings_button")
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = stringResource(R.string.cd_admin_settings), tint = InkSecondary)
                }
                Surface(
                    onClick = onLockNow,
                    shape = RoundedCornerShape(12.dp),
                    color = CiawiRedSecondary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(48.dp)
                        .testTag("lock_now_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.action_lock_now), tint = Color.White)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onMinimizeToUseIfp,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, RoyalPrimaryBlue.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalPrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("use_ifp_screen_button")
                ) {
                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buka Desktop Hisense", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onOpenAdmin,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("unlocked_admin_settings_button")
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menu Admin", fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = onLockNow,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CiawiRedSecondary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("lock_now_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Selesai & Kunci",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarFolderItem(
    collapsed: Boolean,
    selected: Boolean,
    icon: ImageVector,
    label: String,
    count: Int,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (selected) accentColor.copy(alpha = 0.12f) else Color.Transparent
    val textColor = if (selected) accentColor else InkSecondary
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (collapsed) 8.dp else 12.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = if (collapsed) Modifier else Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accentColor else InkMuted,
                modifier = Modifier.size(20.dp)
            )
            AnimatedVisibility(visible = !collapsed) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!collapsed) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) accentColor else Color(0xFFEEF3FA)
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else InkSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun MainWorkspaceTopBar(
    uiState: IfpGuardUiState,
    hasPersonalTeacher: Boolean,
    selectedFolderTitle: String,
    itemCount: Int,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onReopenUpdatePopup: () -> Unit
) {
    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, GoldOutlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasPersonalTeacher) Icons.Rounded.FolderOpen else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = RoyalPrimaryBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (hasPersonalTeacher) selectedFolderTitle else "Layar IFP Siap Mengajar",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasPersonalTeacher) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = RoyalPrimaryContainer
                        ) {
                            Text(
                                text = "$itemCount item",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RoyalPrimaryOnContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (hasPersonalTeacher) {
                        "Ketuk materi untuk membuka langsung · File yang pernah dibuka siap dipakai offline"
                    } else {
                        "SMK Bhakti Kencana Ciawi · Ruang ${uiState.config.roomName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasPersonalTeacher) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    placeholder = { Text("Cari file atau link...") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = InkMuted)
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFF8FAFD),
                        unfocusedContainerColor = Color(0xFFF8FAFD),
                        focusedBorderColor = RoyalPrimaryBlue,
                        unfocusedBorderColor = GoldOutlineSubtle
                    ),
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 300.dp)
                        .testTag("materials_search_input")
                )

                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("materials_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang materi", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh")
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InternetServerStatusPill(
                    isInternetConnected = uiState.isInternetConnected,
                    connectionState = uiState.connectionState,
                    compact = true
                )
                VersionTagBadge(
                    availableUpdate = uiState.availableAppUpdate,
                    onClickUpdate = onReopenUpdatePopup
                )
            }
        }
    }
}

@Composable
private fun CompactTopHeader(
    uiState: IfpGuardUiState,
    greetingWord: String,
    teacherName: String,
    remainingText: String,
    onMinimizeToUseIfp: () -> Unit,
    onOpenAdmin: () -> Unit,
    onLockNow: () -> Unit,
    onReopenUpdatePopup: () -> Unit
) {
    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, GoldOutlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                        contentDescription = stringResource(R.string.cd_school_logo),
                        modifier = Modifier.size(30.dp)
                    )
                    Column {
                        Text(
                            text = "$greetingWord, $teacherName",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("unlocked_teacher_greeting")
                        )
                        Text(
                            text = "${uiState.config.roomName} · Sesi $remainingText",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalPrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                VersionTagBadge(
                    availableUpdate = uiState.availableAppUpdate,
                    onClickUpdate = onReopenUpdatePopup
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onMinimizeToUseIfp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("use_ifp_screen_button")
                ) {
                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Desktop", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenAdmin,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("unlocked_admin_settings_button")
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = stringResource(R.string.cd_admin_settings), modifier = Modifier.size(18.dp))
                }
                Button(
                    onClick = onLockNow,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CiawiRedSecondary, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("lock_now_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kunci", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MaterialsContentGrid(
    uiState: IfpGuardUiState,
    folders: List<TeacherFolderDto>,
    allMaterials: List<TeacherMaterialItemDto>,
    materials: List<TeacherMaterialItemDto>,
    folderNameMap: Map<String, String>,
    selectedFolderFilter: String,
    searchQuery: String,
    onSelectFolder: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenMaterial: (TeacherMaterialItemDto) -> Unit,
    onSaveToIfp: (TeacherMaterialItemDto) -> Unit
) {
    val isInsideSpecificFolder =
        selectedFolderFilter != FILTER_ALL && selectedFolderFilter != FILTER_RECENT
    val trimmedQuery = searchQuery.trim().lowercase()
    val visibleFolders = remember(folders, selectedFolderFilter, trimmedQuery) {
        if (selectedFolderFilter != FILTER_ALL) {
            emptyList()
        } else if (trimmedQuery.isBlank()) {
            folders
        } else {
            folders.filter { it.name.lowercase().contains(trimmedQuery) }
        }
    }
    val folderCountMap = remember(allMaterials) {
        allMaterials.groupingBy { it.folderId.ifBlank { "f_umum" } }.eachCount()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.teacherMaterialError != null) {
            Surface(
                color = KencanaGoldContainer,
                border = BorderStroke(1.dp, KencanaGoldPrimary.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = KencanaGoldOnContainer, modifier = Modifier.size(20.dp))
                    Text(
                        text = uiState.teacherMaterialError,
                        style = MaterialTheme.typography.bodySmall,
                        color = KencanaGoldOnContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Breadcrumb bar when browsing inside a specific teacher folder
        if (isInsideSpecificFolder) {
            val activeFolderTitle = folderNameMap[selectedFolderFilter] ?: "Folder"
            Surface(
                color = Color.White,
                border = BorderStroke(1.dp, GoldOutlineSubtle),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { onSelectFolder(FILTER_ALL) },
                        shape = RoundedCornerShape(10.dp),
                        color = RoyalPrimaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .testTag("breadcrumb_all_folders")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali ke semua folder",
                                tint = RoyalPrimaryBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Semua Folder",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = RoyalPrimaryOnContainer
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = InkMuted,
                        modifier = Modifier.size(20.dp)
                    )

                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = KencanaGoldPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = activeFolderTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = RoyalPrimaryContainer
                    ) {
                        Text(
                            text = "${materials.size} file",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = RoyalPrimaryOnContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        when {
            uiState.isLoadingTeacherMaterials && materials.isEmpty() && visibleFolders.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = RoyalPrimaryBlue)
                        Text(
                            text = "Memuat folder & materi pribadi guru...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
            }
            materials.isEmpty() && visibleFolders.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        modifier = Modifier.widthIn(max = 520.dp),
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(RoyalPrimaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selectedFolderFilter == FILTER_RECENT) Icons.Rounded.History else Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = RoyalPrimaryBlue,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Text(
                                text = if (selectedFolderFilter == FILTER_RECENT) {
                                    "Belum Ada Materi yang Dibuka"
                                } else {
                                    "Folder Ini Masih Kosong"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Unggah file PDF, PPTX, Word, Excel, Gambar, Video, atau Tautan YouTube/Canva dari HP/Laptop Anda lewat Portal Guru (ifp.adminbkc.web.id/guru), lalu tekan Muat Ulang.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isInsideSpecificFolder) {
                                    OutlinedButton(
                                        onClick = { onSelectFolder(FILTER_ALL) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RoyalPrimaryBlue.copy(alpha = 0.45f)),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Semua Folder")
                                    }
                                }
                                Button(
                                    onClick = onRefresh,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalPrimaryBlue),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Muat Ulang Materi")
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 290.dp),
                    contentPadding = PaddingValues(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("teacher_materials_grid")
                ) {
                    // Prominent First-Screen Folder Cards so teachers can open saved folders immediately after unlock
                    if (visibleFolders.isNotEmpty()) {
                        item(
                            key = "section_folders_header",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            WorkspaceSectionHeader(
                                icon = Icons.Rounded.Folder,
                                iconTint = KencanaGoldPrimary,
                                iconBg = KencanaGoldContainer,
                                title = "Folder Materi Saya",
                                badgeText = "${visibleFolders.size} folder",
                                subtitle = "Ketuk folder untuk langsung membuka file materi di IFP tanpa perlu membuka web"
                            )
                        }
                        items(visibleFolders, key = { "folder_${it.id}" }) { folder ->
                            val fileCount = folderCountMap[folder.id] ?: 0
                            FolderBootstrapCard(
                                folder = folder,
                                fileCount = fileCount,
                                onClick = { onSelectFolder(folder.id) }
                            )
                        }
                    }

                    if (materials.isNotEmpty()) {
                        if (visibleFolders.isNotEmpty()) {
                            item(
                                key = "section_files_header",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Column {
                                    HorizontalDivider(
                                        color = GoldOutlineSubtle,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                                    )
                                    WorkspaceSectionHeader(
                                        icon = Icons.Rounded.FolderOpen,
                                        iconTint = RoyalPrimaryBlue,
                                        iconBg = RoyalPrimaryContainer,
                                        title = if (trimmedQuery.isNotBlank()) "Hasil Pencarian Materi" else "Semua File Tersimpan",
                                        badgeText = "${materials.size} file",
                                        subtitle = "Ketuk Buka Materi untuk langsung menampilkan file di aplikasi IFP"
                                    )
                                }
                            }
                        }
                        items(materials, key = { it.id }) { item ->
                            MaterialBootstrapCard(
                                item = item,
                                folderName = folderNameMap[item.folderId] ?: "Umum",
                                isOfflineReady = item.id in uiState.cachedMaterialIds,
                                onOpen = { onOpenMaterial(item) },
                                onSaveToIfp = { onSaveToIfp(item) }
                            )
                        }
                    } else if (visibleFolders.isNotEmpty() && !uiState.isLoadingTeacherMaterials) {
                        item(
                            key = "empty_files_tip_card",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, GoldOutlineSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(RoyalPrimaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = RoyalPrimaryBlue,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Belum Ada File di Akun Anda",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "Unggah materi (PDF, PPTX, Word, Video, atau Tautan) dari HP/Laptop lewat Portal Guru (ifp.adminbkc.web.id/guru), lalu tekan Muat Ulang agar otomatis muncul di folder di atas.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSecondary
                                        )
                                    }
                                    Button(
                                        onClick = onRefresh,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalPrimaryBlue),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Muat Ulang")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSectionHeader(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    badgeText: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkPrimary
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = iconBg
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = iconTint,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FolderBootstrapCard(
    folder: TeacherFolderDto,
    fileCount: Int,
    onClick: () -> Unit
) {
    val hasFiles = fileCount > 0
    val iconBg = if (hasFiles) KencanaGoldContainer else RoyalPrimaryContainer
    val iconTint = if (hasFiles) KencanaGoldPrimary else RoyalPrimaryBlue

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasFiles) KencanaGoldPrimary.copy(alpha = 0.28f) else GoldOutlineSubtle
        ),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("folder_card_${folder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasFiles) Icons.Rounded.Folder else Icons.Rounded.FolderOpen,
                    contentDescription = "Folder ${folder.name}",
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hasFiles) {
                        "$fileCount materi siap dibuka"
                    } else {
                        "Belum ada file di folder ini"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasFiles) InkSecondary else InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (hasFiles) RoyalPrimaryContainer else Color(0xFFF1F5F9)
            ) {
                Text(
                    text = "$fileCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (hasFiles) RoyalPrimaryOnContainer else InkMuted,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Buka folder ${folder.name}",
                tint = RoyalPrimaryBlue,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private data class FileVisualStyle(
    val icon: ImageVector,
    val fgColor: Color,
    val bgColor: Color,
    val badgeLabel: String
)

private fun resolveFileVisualStyle(item: TeacherMaterialItemDto): FileVisualStyle {
    if (item.kind == "link") {
        return FileVisualStyle(Icons.Rounded.Link, FileLinkSky, FileLinkSkyBg, "LINK")
    }
    return when (item.ext.trim().lowercase().removePrefix(".")) {
        "pdf" -> FileVisualStyle(Icons.Rounded.PictureAsPdf, FilePdfRed, FilePdfRedBg, "PDF")
        "ppt", "pptx" -> FileVisualStyle(Icons.Rounded.Slideshow, FilePptAmber, FilePptAmberBg, item.ext.uppercase())
        "doc", "docx" -> FileVisualStyle(Icons.Rounded.Description, FileDocBlue, FileDocBlueBg, item.ext.uppercase())
        "xls", "xlsx" -> FileVisualStyle(Icons.Rounded.TableChart, FileXlsIndigo, FileXlsIndigoBg, item.ext.uppercase())
        "jpg", "jpeg", "png", "webp" -> FileVisualStyle(Icons.Rounded.Image, FileImgViolet, FileImgVioletBg, item.ext.uppercase())
        "mp4" -> FileVisualStyle(Icons.Rounded.PlayCircle, FileVidRose, FileVidRoseBg, "VIDEO")
        "mp3" -> FileVisualStyle(Icons.Rounded.AudioFile, FileVidRose, FileVidRoseBg, "AUDIO")
        "zip" -> FileVisualStyle(Icons.Rounded.FolderZip, FileZipSlate, FileZipSlateBg, "ZIP")
        else -> FileVisualStyle(Icons.Rounded.InsertDriveFile, FileZipSlate, FileZipSlateBg, item.ext.uppercase().ifBlank { "FILE" })
    }
}

@Composable
private fun MaterialBootstrapCard(
    item: TeacherMaterialItemDto,
    folderName: String,
    isOfflineReady: Boolean,
    onOpen: () -> Unit,
    onSaveToIfp: () -> Unit
) {
    val style = remember(item.kind, item.ext) { resolveFileVisualStyle(item) }
    val isLink = item.kind == "link"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, GoldOutlineSubtle),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("material_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Rich Color-Coded File Icon + Title + Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(style.bgColor)
                        .border(1.dp, style.fgColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = style.badgeLabel,
                        tint = style.fgColor,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.title.ifBlank { item.fileName },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = style.bgColor
                        ) {
                            Text(
                                text = style.badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = style.fgColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = if (isLink) folderName else "$folderName · ${TeacherMaterialManager.formatBytes(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Status Badges Row (Siap Offline + Rahasia Auto-Hapus)
            if (isOfflineReady || item.secretAutoClean) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isOfflineReady && !isLink) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = RoyalPrimaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = RoyalPrimaryBlue, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Siap Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RoyalPrimaryOnContainer
                                )
                            }
                        }
                    }
                    if (item.secretAutoClean) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CiawiRedContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = CiawiRedSecondary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Rahasia · Auto-Hapus",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CiawiRedSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons Row (Buka Materi + Simpan ke Berkas IFP) — strictly >= 48.dp touch targets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalPrimaryBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("material_open_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLink) "Buka Tautan" else "Buka Materi",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (!isLink) {
                    OutlinedButton(
                        onClick = onSaveToIfp,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, KencanaGoldPrimary.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = KencanaGoldPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("material_save_ifp_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SaveAlt,
                            contentDescription = "Simpan ke Berkas IFP",
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Simpan Berkas",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenericSessionWorkspace(
    uiState: IfpGuardUiState,
    greetingWord: String,
    teacherName: String,
    sourceLabel: String,
    remainingText: String,
    onExtendMinutes: (Int) -> Unit,
    onMinimizeToUseIfp: () -> Unit,
    onLockNow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            cornerRadius = 22.dp,
            highlightAccent = RoyalPrimaryBlue,
            contentPadding = PaddingValues(28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(RoyalPrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = RoyalPrimaryBlue,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.WavingHand, contentDescription = null, tint = KencanaGoldPrimary, modifier = Modifier.size(20.dp))
                    Text(
                        text = "$greetingWord, $teacherName",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                }

                GlassPill(tint = RoyalPrimaryBlue) {
                    Text(
                        text = "${uiState.config.roomName} · $sourceLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = RoyalPrimaryBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFD),
                    border = BorderStroke(1.dp, GoldOutlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (uiState.sessionRemainingSeconds >= 0L) "Sisa Waktu Sesi" else "Mode Kunci Manual",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        Text(
                            text = remainingText,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InkPrimary
                        )
                        if (uiState.sessionRemainingSeconds >= 0L) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onExtendMinutes(15) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("15 Menit")
                                }
                                OutlinedButton(
                                    onClick = { onExtendMinutes(30) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("30 Menit")
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KencanaGoldContainer,
                    border = BorderStroke(1.dp, KencanaGoldPrimary.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tip: Buka layar IFP menggunakan Token Pribadi Guru, Kartu RFID, atau Scan QR agar Folder & Materi Mengajar Pribadi Anda langsung tampil otomatis di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KencanaGoldOnContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onMinimizeToUseIfp,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Desktop Hisense", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onLockNow,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CiawiRedSecondary, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Selesai & Kunci", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun resolveSelectedFolderTitle(
    selectedFilter: String,
    folders: List<TeacherFolderDto>
): String = when (selectedFilter) {
    FILTER_ALL -> "Semua Materi Pribadi"
    FILTER_RECENT -> "Terakhir Dibuka"
    else -> folders.firstOrNull { it.id == selectedFilter }?.name ?: "Folder Materi"
}

internal fun formatDurationHms(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        "%02d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
