package com.crystallistings.app.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.SALES_TAX_RATE_REFUSED
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.parseSalesTaxRate

// Colours from docs/mockups.
private val ConnectedGreen = Color(0xFF1F7A4D)
private val ProblemRed = Color(0xFFB3261E)

/**
 * Settings: the Samba share ([samba], changed with [onSambaChange]) with Test connection and what it found
 * ([status]), the two storage switches, the [galleryFolder] ([onPickGalleryFolder] opens Android's folder picker), and
 * her [salesTaxRate] as typed. Every change is handed straight back, to be saved.
 */
@Composable
fun SettingsScreen(
    samba: SambaSettings,
    removeAfterUpload: Boolean,
    homeWifiOnly: Boolean,
    status: ConnectionStatus?,
    onSambaChange: (SambaSettings) -> Unit,
    onRemoveAfterUploadChange: (Boolean) -> Unit,
    onHomeWifiOnlyChange: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onBack: () -> Unit,
    rebuild: RebuildStatus? = null,
    onRebuild: () -> Unit = {},
    salesTaxRate: String = "",
    onSalesTaxRateChange: (String) -> Unit = {},
    galleryFolder: GalleryFolderStatus? = null,
    onPickGalleryFolder: () -> Unit = {},
    onUsePictures: () -> Unit = {},
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                Modifier.padding(start = 12.dp, top = 20.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to listings")
                }
                Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Section("Samba share") {
                    SambaFields(samba, onSambaChange)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { status?.let { StatusLine(it) } }
                        OutlinedButton(
                            onClick = onTestConnection,
                            enabled = status != ConnectionStatus.Testing,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Test connection", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Section("Phone storage", spacing = 0.dp) {
                    SwitchRow(
                        "Remove from phone after upload",
                        "Only after every photo is verified on the share",
                        removeAfterUpload,
                        onRemoveAfterUploadChange,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(
                        "Upload only on home Wi-Fi",
                        // docs/spec.md wins over the mockup here: the switch is about mobile data, not reaching the server.
                        "Waits for Wi-Fi, never uses mobile data",
                        homeWifiOnly,
                        onHomeWifiOnlyChange,
                    )
                    galleryFolder?.let {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        GalleryFolderRow(it, onPickGalleryFolder, onUsePictures)
                    }
                }
                Section("Bulk purchases") {
                    SettingField(
                        "Sales tax rate",
                        salesTaxRate,
                        KeyboardType.Decimal,
                        suffix = "%",
                        error = SALES_TAX_RATE_REFUSED.takeIf { salesTaxRate.isNotBlank() && parseSalesTaxRate(salesTaxRate) == null },
                        onChange = onSalesTaxRateChange,
                    )
                }
                Section("New phone") {
                    Text(
                        "Brings back the listings already on the share, with thumbnails. Folders that never finished sending are skipped.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { rebuild?.let { RebuildLine(it) } }
                        OutlinedButton(
                            onClick = onRebuild,
                            enabled = rebuild !is RebuildStatus.Rebuilding,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Rebuild from share", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SambaFields(samba: SambaSettings, onChange: (SambaSettings) -> Unit) {
    SettingField("Server", samba.server, KeyboardType.Uri) { onChange(samba.copy(server = it)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingField("Share", samba.share, modifier = Modifier.weight(1f)) { onChange(samba.copy(share = it)) }
        SettingField("Folder", samba.folder, modifier = Modifier.weight(1f)) { onChange(samba.copy(folder = it)) }
    }
    SettingField("Username", samba.username) { onChange(samba.copy(username = it)) }
    SettingField("Password", samba.password, KeyboardType.Password, PasswordVisualTransformation()) {
        onChange(samba.copy(password = it))
    }
}

@Composable
private fun SettingField(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    modifier: Modifier = Modifier.fillMaxWidth(),
    suffix: String? = null,
    error: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = visualTransformation,
        // Server names, shares and logins are typed exactly: no capitals or corrections added.
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = keyboard,
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    )
}

@Composable
private fun StatusLine(status: ConnectionStatus) {
    val (text, color) = when (status) {
        ConnectionStatus.Testing -> "Testing…" to MaterialTheme.colorScheme.onSurfaceVariant
        is ConnectionStatus.Tested ->
            status.result.message to if (status.result.connected) ConnectedGreen else ProblemRed
    }
    DotLine(text, color)
}

@Composable
private fun RebuildLine(status: RebuildStatus) {
    val (text, color) = when (status) {
        is RebuildStatus.Rebuilding ->
            (if (status.total == 0) "Looking on the share…" else "Rebuilding · ${status.done} of ${status.total}") to
                MaterialTheme.colorScheme.onSurfaceVariant
        is RebuildStatus.Finished -> status.message to if (status.failed) ProblemRed else ConnectedGreen
    }
    DotLine(text, color)
}

/** A coloured dot, then [text] in the same colour. */
@Composable
private fun DotLine(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(
            text,
            modifier = Modifier.padding(start = 6.dp),
            color = color,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun Section(title: String, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title.uppercase(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
        }
    }
}

/** The gallery folder's name, which opens the folder picker when tapped; then what to know about it. */
@Composable
private fun GalleryFolderRow(folder: GalleryFolderStatus, onPick: () -> Unit, onUsePictures: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPick).padding(top = 12.dp, bottom = 4.dp)) {
        Text("Gallery folder", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(folder.label, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
    }
    folder.refused?.let { Text(it, fontSize = 13.sp, color = ProblemRed, lineHeight = 18.sp) }
    Text(
        "If Google Photos backs up all device folders, it will include this one.",
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 18.sp,
    )
    if (folder.picked) {
        TextButton(onClick = onUsePictures) { Text("Use Pictures", fontWeight = FontWeight.SemiBold) }
    }
}

/** A switch with its name and what it does; the whole row toggles it. */
@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}
