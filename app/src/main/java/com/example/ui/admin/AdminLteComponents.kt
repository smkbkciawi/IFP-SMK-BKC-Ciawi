package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AdminLteBorder
import com.example.ui.theme.AdminLteCardBg
import com.example.ui.theme.AdminLteInk
import com.example.ui.theme.AdminLteMuted
import com.example.ui.theme.AdminLteSidebarActive
import com.example.ui.theme.AdminLteSidebarBg
import com.example.ui.theme.AdminLteSidebarBrandBg
import com.example.ui.theme.AdminLteSidebarText

enum class AdminLteSection(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    CLASSES("Data Kelas", Icons.Rounded.Class),
    TEACHERS("Guru & Token", Icons.Rounded.Group),
    SERVER("Server & Sistem", Icons.Rounded.Dns)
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
            .width(248.dp)
            .fillMaxHeight()
            .background(AdminLteSidebarBg)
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
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.logo_smk_bkc_ciawi),
                contentDescription = "Logo SMK Bhakti Kencana Ciawi",
                modifier = Modifier.size(36.dp)
            )
            Column {
                Text(
                    text = "IFP SMK BKC",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ciawi · AdminLTE",
                    style = MaterialTheme.typography.labelMedium,
                    color = AdminLteSidebarText
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Active Panel Summary Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "PANEL AKTIF",
                style = MaterialTheme.typography.labelMedium,
                color = AdminLteSidebarText.copy(alpha = 0.65f),
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = activeClassName,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        Spacer(modifier = Modifier.height(10.dp))

        // Navigation Items
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AdminLteSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) AdminLteSidebarActive else Color.Transparent)
                        .clickable { onSelectSection(section) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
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
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) Color.White else AdminLteSidebarText
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Exit Admin Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExitAdmin)
                .padding(horizontal = 20.dp, vertical = 16.dp)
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
                color = AdminLteSidebarText
            )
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
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    Column {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = AdminLteInk,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Home / $sectionTitle",
                            style = MaterialTheme.typography.labelMedium,
                            color = AdminLteMuted
                        )
                    }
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
                        tint = AdminLteMuted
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
        shape = RoundedCornerShape(10.dp),
        color = accentColor,
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.22f),
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.CenterEnd)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineLarge,
                    color = contentColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.92f)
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
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AdminLteInk,
                    fontWeight = FontWeight.SemiBold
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
