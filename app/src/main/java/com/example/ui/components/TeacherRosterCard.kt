package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DEFAULT_SCHOOL_SERVER_URL
import com.example.data.TeacherEntry
import com.example.pdf.TeacherAccessCardData
import com.example.pdf.TeacherCardPdfGenerator
import com.example.security.TotpEngine
import com.example.ui.IssuedTeacherToken
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherRosterCard(
    teachers: List<TeacherEntry>,
    lastIssuedToken: IssuedTeacherToken?,
    importedTeacherSummary: String?,
    hasCasaOsUrl: Boolean,
    serverUrl: String = DEFAULT_SCHOOL_SERVER_URL,
    onAddTeacher: (name: String, username: String, telegramUserId: String, guestMinutes: Int) -> Unit,
    onImportTeachersXlsx: () -> Unit,
    onDismissImportedSummary: () -> Unit,
    onRotateToken: (TeacherEntry) -> Unit,
    onDeleteTeacher: (TeacherEntry) -> Unit,
    onSyncFromServer: () -> Unit,
    onDismissIssuedToken: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var teacherName by remember { mutableStateOf("") }
    var teacherUsername by remember { mutableStateOf("") }
    var telegramUserId by remember { mutableStateOf("") }
    var guestMinutes by remember { mutableIntStateOf(0) } // 0 = permanent
    val knownTokens = remember { mutableStateMapOf<String, String>() }
    var pendingPdfCards by remember { mutableStateOf<List<TeacherAccessCardData>>(emptyList()) }
    var pendingSingleCardMode by remember { mutableStateOf(false) }

    LaunchedEffect(lastIssuedToken) {
        if (lastIssuedToken != null && lastIssuedToken.rawSixDigitToken.length == 6) {
            if (lastIssuedToken.username.isNotBlank()) {
                knownTokens[lastIssuedToken.username.lowercase()] = lastIssuedToken.rawSixDigitToken
            }
            knownTokens[lastIssuedToken.teacherName.lowercase()] = lastIssuedToken.rawSixDigitToken
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val cardsToPrint = pendingPdfCards
        val singleMode = pendingSingleCardMode
        if (uri != null && cardsToPrint.isNotEmpty()) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        TeacherCardPdfGenerator.writeCardsPdf(
                            context = context,
                            outputUri = uri,
                            cards = cardsToPrint,
                            portalUrl = serverUrl.ifBlank { DEFAULT_SCHOOL_SERVER_URL },
                            singleCardPageSize = singleMode
                        )
                    }.getOrDefault(false)
                }
                onShowMessage(
                    if (ok) {
                        "Kartu Akses Guru PDF (${cardsToPrint.size} kartu · 85.6×54mm menyamping) berhasil disimpan!"
                    } else {
                        "Gagal menyimpan file PDF kartu akses guru"
                    }
                )
            }
        }
    }

    fun launchPdfExport(cards: List<TeacherAccessCardData>, fileName: String, singleCardSize: Boolean) {
        if (cards.isEmpty()) {
            onShowMessage("Belum ada data guru untuk dicetak kartunya")
            return
        }
        pendingPdfCards = cards
        pendingSingleCardMode = singleCardSize
        savePdfLauncher.launch(fileName)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daftar Guru & Token Akses",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${teachers.size} guru tersimpan (aktif online & cache offline)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (hasCasaOsUrl) {
                    IconButton(
                        onClick = onSyncFromServer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_sync_teachers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sinkron daftar guru dari CasaOS",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Highlight card showing newly created/rotated 6-digit token once for Admin to share
            if (lastIssuedToken != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Token Baru · ${lastIssuedToken.teacherName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissIssuedToken,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup info token",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = TotpEngine.formatCodeSpaced(lastIssuedToken.rawSixDigitToken),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("issued_teacher_token_text")
                        )

                        if (lastIssuedToken.username.isNotBlank()) {
                            Text(
                                text = "Username Login Guru: @${lastIssuedToken.username}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Text(
                            text = "${lastIssuedToken.expiresLabel} · Salin & kirim ke guru sekarang (password/token tidak disimpan polos).",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        OutlinedButton(
                            onClick = {
                                val userLine = lastIssuedToken.username.takeIf { it.isNotBlank() }
                                    ?.let { "\nUsername: $it" }
                                    .orEmpty()
                                val msg = "Akun IFP SMK BKC Ciawi\nNama: ${lastIssuedToken.teacherName}$userLine\nPassword/Token: ${lastIssuedToken.rawSixDigitToken}"
                                copyToClipboard(context, "Akun Guru IFP", msg)
                                onShowMessage("Akun & token ${lastIssuedToken.teacherName} disalin")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("copy_issued_teacher_token_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Salin untuk WA / Telegram")
                        }

                        Button(
                            onClick = {
                                val slug = (lastIssuedToken.username.ifBlank { lastIssuedToken.teacherName })
                                    .lowercase()
                                    .replace(Regex("[^a-z0-9]+"), "-")
                                    .trim('-')
                                    .ifBlank { "guru" }
                                val isTemp = !lastIssuedToken.expiresLabel.contains("tetap", ignoreCase = true)
                                launchPdfExport(
                                    cards = listOf(
                                        TeacherAccessCardData(
                                            name = lastIssuedToken.teacherName,
                                            username = lastIssuedToken.username,
                                            sixDigitToken = lastIssuedToken.rawSixDigitToken,
                                            badgeLabel = if (isTemp) "BERJANGKA" else "GURU TETAP"
                                        )
                                    ),
                                    fileName = "kartu-akses-$slug-cr80.pdf",
                                    singleCardSize = true
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("export_issued_teacher_card_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Simpan Kartu ID Menyamping (PDF 85.6×54mm)")
                        }
                    }
                }
            }

            if (!importedTeacherSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hasil Impor Excel Guru",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissImportedSummary,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup hasil impor",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = importedTeacherSummary.lines().take(6).joinToString("\n") +
                                if (importedTeacherSummary.lines().size > 6) "\n..." else "",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, "Daftar Token Guru Excel", importedTeacherSummary)
                                onShowMessage("Semua token guru hasil impor disalin")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Salin Semua Token Guru")
                        }
                    }
                }
            }

            // Form to add a new teacher and immediately issue a 6-digit password/token
            OutlinedTextField(
                value = teacherName,
                onValueChange = { teacherName = it.take(40) },
                label = { Text("Nama Guru") },
                placeholder = { Text("Masukkan nama lengkap guru") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_add_teacher_name_input")
            )

            OutlinedTextField(
                value = teacherUsername,
                onValueChange = { next ->
                    teacherUsername = next.lowercase().filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }.take(28)
                },
                label = { Text("Username Login Guru (Opsional · otomatis dari nama)") },
                placeholder = { Text("Masukkan username huruf kecil") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_add_teacher_username_input")
            )

            OutlinedTextField(
                value = telegramUserId,
                onValueChange = { next -> telegramUserId = next.filter { it.isDigit() }.take(20) },
                label = { Text("ID Telegram Guru (Opsional · untuk Scan QR Bot)") },
                placeholder = { Text("Masukkan angka ID Telegram") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_add_teacher_tg_input")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to "Guru Tetap",
                    30 to "30 Menit",
                    120 to "2 Jam",
                    1440 to "1 Hari",
                    10080 to "7 Hari"
                ).forEach { (mins, label) ->
                    FilterChip(
                        selected = guestMinutes == mins,
                        onClick = { guestMinutes = mins },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = {
                    if (teacherName.isNotBlank()) {
                        onAddTeacher(
                            teacherName.trim(),
                            teacherUsername.trim(),
                            telegramUserId.trim(),
                            guestMinutes
                        )
                        teacherName = ""
                        teacherUsername = ""
                        telegramUserId = ""
                        guestMinutes = 0
                    }
                },
                enabled = teacherName.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("admin_add_teacher_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Tambah Guru & Buat Token")
            }

            OutlinedButton(
                onClick = onImportTeachersXlsx,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_import_teachers_xlsx_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Impor Daftar Guru dari Excel (.xlsx)")
            }
            Text(
                text = "Format .xlsx: Kolom A = Nama Guru, Kolom B = Username (opsional), Kolom C = Password/Token 6 digit (opsional), Kolom D = ID Telegram (opsional).",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (teachers.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        val allCards = teachers.filter { it.active }.map { t ->
                            val tok = knownTokens[t.username.lowercase()]
                                ?: knownTokens[t.name.lowercase()]
                                ?: ""
                            TeacherAccessCardData(
                                name = t.name,
                                username = t.username,
                                sixDigitToken = tok,
                                badgeLabel = if (t.expiresAtMillis > 0L) "BERJANGKA" else "GURU TETAP"
                            )
                        }
                        launchPdfExport(
                            cards = allCards,
                            fileName = "kartu-akses-guru-smk-bkc-a4.pdf",
                            singleCardSize = false
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_all_teacher_cards_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Cetak Semua Kartu Akses PDF (A4 · 85.6×54mm)")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    teachers.forEach { teacher ->
                        val isTemp = teacher.expiresAtMillis > 0L
                        val isExpired = isTemp && teacher.expiresAtMillis <= System.currentTimeMillis()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = teacher.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val meta = buildString {
                                        if (teacher.username.isNotBlank()) {
                                            append("@${teacher.username} · ")
                                        }
                                        append(
                                            when {
                                                isExpired -> "Kedaluwarsa"
                                                isTemp -> {
                                                    val pattern = if (teacher.expiresAtMillis - System.currentTimeMillis() >= 18 * 3_600_000L) {
                                                        "dd MMM HH:mm"
                                                    } else {
                                                        "HH:mm"
                                                    }
                                                    val until = java.text.SimpleDateFormat(pattern, java.util.Locale("id", "ID"))
                                                        .format(java.util.Date(teacher.expiresAtMillis))
                                                    "Berjangka s.d. $until"
                                                }
                                                else -> "Guru Tetap"
                                            }
                                        )
                                        if (teacher.telegramUserId.isNotBlank()) {
                                            append(" · TG: ${teacher.telegramUserId}")
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isExpired) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }

                                Row {
                                    IconButton(
                                        onClick = {
                                            val tok = knownTokens[teacher.username.lowercase()]
                                                ?: knownTokens[teacher.name.lowercase()]
                                                ?: ""
                                            val slug = (teacher.username.ifBlank { teacher.name })
                                                .lowercase()
                                                .replace(Regex("[^a-z0-9]+"), "-")
                                                .trim('-')
                                                .ifBlank { "guru" }
                                            launchPdfExport(
                                                cards = listOf(
                                                    TeacherAccessCardData(
                                                        name = teacher.name,
                                                        username = teacher.username,
                                                        sixDigitToken = tok,
                                                        badgeLabel = if (teacher.expiresAtMillis > 0L) "BERJANGKA" else "GURU TETAP"
                                                    )
                                                ),
                                                fileName = "kartu-akses-$slug-cr80.pdf",
                                                singleCardSize = true
                                            )
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Badge,
                                            contentDescription = "Cetak Kartu ID PDF untuk ${teacher.name}",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRotateToken(teacher) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Acak token baru untuk ${teacher.name}",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteTeacher(teacher) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus ${teacher.name}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Daftar guru di APK masih kosong",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Jika guru sudah dibuat di Web Admin, tekan tombol di bawah untuk menarik semua data guru & token dari server CasaOS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasCasaOsUrl) {
                            Button(
                                onClick = onSyncFromServer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("empty_teachers_sync_from_web_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Tarik Daftar Guru dari Web Sekarang")
                            }
                        }
                    }
                }
            }
        }
    }
}
