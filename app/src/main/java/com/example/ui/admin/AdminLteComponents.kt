package com.example.ui.admin

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AdminLteBorder
import com.example.ui.theme.AdminLteCardBg
import com.example.ui.theme.AdminLteDanger
import com.example.ui.theme.AdminLteInk
import com.example.ui.theme.AdminLteMuted
import com.example.ui.theme.AdminLteSidebarActive
import com.example.ui.theme.AdminLteSidebarBg
import com.example.ui.theme.AdminLteSidebarBrandBg
import com.example.ui.theme.AdminLteSidebarText
import com.example.ui.theme.DarkGoldAccent
import com.example.ui.theme.RoyalPrimaryContainer
import com.example.ui.theme.RoyalPrimaryOnContainer

enum class AdminLteSection(val label: String, val shortLabel: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", "Beranda", Icons.Rounded.Dashboard),
    CLASSES("Data Kelas", "Kelas", Icons.Rounded.Class),
    TEACHERS("Guru & Token", "Guru", Icons.Rounded.Group),
    SERVER("Server & Sistem", "Server", Icons.Rounded.Dns)
}

@Composable
fun AdminLteSidebar(
    selectedSection: AdminLteSection,
    activeClassName: String,
    onSelectSection: (AdminLteSection) -> Unit,
    onExitAdmin: () -> Unit,
    isCollapsed: Boolean = false,
    onToggleCollapse: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(if (isCollapsed) 82.dp else 264.dp)
            .fillMaxHeight()
            .background(AdminLteSidebarBg)
            .animateContentSize()
            .statusBarsPadding()
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AdminLteSidebarBrandBg)
                .padding(horizontal = if (isCollapsed) 12.dp else 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(11.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                    contentDescription = "Logo SMK Bhakti Kencana Ciawi",
                    modifier = Modifier
                        .size(40.dp)
                        .padding(3.dp)
                )
            }
            if (!isCollapsed) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IFP SMK BKC",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Ciawi · Smart Admin",
                        style = MaterialTheme.typography.labelMedium,
                        color = DarkGoldAccent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

        // Active Panel Summary Pill
        if (!isCollapsed) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminLteSidebarActive.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, AdminLteSidebarActive.copy(alpha = 0.36f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF60A5FA))
                        )
                        Text(
                            text = "PANEL AKTIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF93C5FD),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = activeClassName.ifBlank { "Belum dipilih" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Collapse / Expand Button on Wide Screens
        if (onToggleCollapse != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isCollapsed) {
                    Text(
                        text = "MENU UTAMA",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_sidebar_collapse_button")
                ) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                        contentDescription = if (isCollapsed) "Perluas Sidebar" else "Lipat Sidebar",
                        tint = AdminLteSidebarText
                    )
                }
            }
        } else if (!isCollapsed) {
            Text(
                text = "MENU UTAMA",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B),
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp)
            )
        }

        // Navigation Items
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdminLteSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                val itemModifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isSelected) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    listOf(AdminLteSidebarActive, Color(0xFF3B82F6))
                                )
                            )
                        } else {
                            Modifier.background(Color.Transparent)
                        }
                    )
                    .clickable { onSelectSection(section) }
                    .padding(
                        horizontal = if (isCollapsed) 0.dp else 14.dp,
                        vertical = 13.dp
                    )
                    .testTag("admin_nav_${section.name.lowercase()}")

                Row(
                    modifier = itemModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = section.label,
                        tint = if (isSelected) Color.White else AdminLteSidebarText,
                        modifier = Modifier.size(21.dp)
                    )
                    if (!isCollapsed) {
                        Text(
                            text = section.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) Color.White else AdminLteSidebarText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

        // Exit Admin Button
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AdminLteDanger.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, AdminLteDanger.copy(alpha = 0.30f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onExitAdmin)
                .testTag("admin_sidebar_exit_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCollapsed) 0.dp else 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = "Keluar Menu Admin",
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(20.dp)
                )
                if (!isCollapsed) {
                    Text(
                        text = "Kembali ke Layar",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFCA5A5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AdminLteMobileBottomBar(
    selectedSection: AdminLteSection,
    onSelectSection: (AdminLteSection) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = AdminLteBorder)
        NavigationBar(
            containerColor = AdminLteCardBg,
            contentColor = AdminLteInk,
            windowInsets = WindowInsets.navigationBars,
            tonalElevation = 0.dp
        ) {
            AdminLteSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelectSection(section) },
                    icon = {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = section.label
                        )
                    },
                    label = {
                        Text(
                            text = section.shortLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = RoyalPrimaryOnContainer,
                        selectedTextColor = RoyalPrimaryOnContainer,
                        indicatorColor = RoyalPrimaryContainer,
                        unselectedIconColor = AdminLteMuted,
                        unselectedTextColor = AdminLteMuted
                    ),
                    modifier = Modifier.testTag("admin_bottom_nav_${section.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun AdminLteTopBar(
    sectionTitle: String,
    showMenuButton: Boolean,
    onOpenDrawer: () -> Unit,
    onExitAdmin: () -> Unit
) {
    Surface(
        color = AdminLteCardBg,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showMenuButton) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, AdminLteBorder)
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_drawer_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Buka atau Lipat Menu Sidebar",
                                tint = AdminLteInk
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = AdminLteInk,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Smart Classroom Admin · $sectionTitle",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminLteMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = RoyalPrimaryContainer,
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Text(
                        text = "● Live Sync",
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalPrimaryOnContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                ) {
                    IconButton(
                        onClick = onExitAdmin,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = "Keluar Admin",
                            tint = AdminLteDanger
                        )
                    }
                }
            }
            HorizontalDivider(color = AdminLteBorder)
        }
    }
}

@Composable
fun AdminLteSmallBox(
    value: String,
    label: String,
    accentColor: Color,
    icon: ImageVector,
    @Suppress("UNUSED_PARAMETER") contentColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = AdminLteCardBg,
        border = BorderStroke(1.dp, AdminLteBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AdminLteInk,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = AdminLteMuted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AdminLteCard(
    title: String,
    accentColor: Color = AdminLteSidebarActive,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AdminLteCardBg,
        border = BorderStroke(1.dp, AdminLteBorder),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accentColor)
            )
            val headerMod = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFAFBFD))
                .then(if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 13.dp)
            Row(
                modifier = headerMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (icon != null) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AdminLteInk,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (trailing != null) trailing()
            }
            HorizontalDivider(color = AdminLteBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}
