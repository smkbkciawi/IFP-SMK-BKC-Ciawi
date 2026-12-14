package com.example.ui.admin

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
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
import com.example.ui.theme.AdminLteInk
import com.example.ui.theme.AdminLteMuted
import com.example.ui.theme.AdminLteSidebarActive
import com.example.ui.theme.AdminLteSidebarBg
import com.example.ui.theme.AdminLteSidebarBrandBg
import com.example.ui.theme.AdminLteSidebarText
import com.example.ui.theme.AdminLteSuccessOnPill
import com.example.ui.theme.AdminLteSuccessPillBg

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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(260.dp)
            .fillMaxHeight()
            .background(AdminLteSidebarBg)
            .statusBarsPadding()
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AdminLteSidebarBrandBg)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                contentDescription = "Logo SMK Bhakti Kencana Ciawi",
                modifier = Modifier.size(38.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "IFP SMK BKC",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Ciawi · AdminLTE",
                    style = MaterialTheme.typography.labelMedium,
                    color = AdminLteSidebarText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

        // Active Panel Summary Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "PANEL AKTIF",
                style = MaterialTheme.typography.labelMedium,
                color = AdminLteSidebarText.copy(alpha = 0.85f),
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = activeClassName.ifBlank { "Belum dipilih" },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

        Spacer(modifier = Modifier.height(10.dp))

        // Navigation Items
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdminLteSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) AdminLteSidebarActive else Color.Transparent)
                        .clickable { onSelectSection(section) }
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                        .testTag("admin_nav_${section.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else AdminLteSidebarText,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else AdminLteSidebarText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

        // Exit Admin Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExitAdmin)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("admin_sidebar_exit_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                contentDescription = "Keluar Menu Admin",
                tint = AdminLteSidebarText,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Kembali ke Layar",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = AdminLteSidebarText
            )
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
                        selectedIconColor = AdminLteSuccessOnPill,
                        selectedTextColor = AdminLteSuccessOnPill,
                        indicatorColor = AdminLteSuccessPillBg,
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
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_drawer_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Buka Menu Sidebar",
                            tint = AdminLteInk
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = AdminLteInk,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Admin IFP · $sectionTitle",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminLteMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onExitAdmin,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = "Keluar Admin",
                        tint = AdminLteInk
                    )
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
    contentColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accentColor,
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.16f),
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.BottomEnd)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    fontWeight = FontWeight.Medium,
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
    trailing: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AdminLteCardBg,
        border = BorderStroke(1.dp, AdminLteBorder),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Classic AdminLTE card-outline top bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accentColor)
            )
            val headerMod = Modifier
                .fillMaxWidth()
                .then(if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp)
            Row(
                modifier = headerMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
