package com.example.degvielascenas

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun parsePromotionDate(value: String): Date? {
    if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) return null
    return try {
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }.parse(value)
    } catch (_: java.text.ParseException) { null }
}

@Composable
internal fun PromotionExpiryField(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val context = LocalContext.current
    var dialogOpen by remember { mutableStateOf(false) }
    Text("Derīga līdz (neobligāti)", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { dialogOpen = true }, enabled = enabled, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (value.isBlank()) "Izvēlēties datumu" else value)
        }
        if (value.isNotBlank()) TextButton(onClick = { onChange("") }, enabled = enabled) { Text("Notīrīt") }
    }
    if (dialogOpen) {
        val currentChange by rememberUpdatedState(onChange)
        DisposableEffect(context) {
            val initial = Calendar.getInstance().apply { parsePromotionDate(value)?.let { time = it } }
            val picker = DatePickerDialog(context, { _, year, month, day ->
                currentChange(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
                dialogOpen = false
            }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH))
            picker.setOnDismissListener { dialogOpen = false }
            picker.show()
            picker.getButton(DialogInterface.BUTTON_POSITIVE)?.text = "Apstiprināt"
            picker.getButton(DialogInterface.BUTTON_NEGATIVE)?.text = "Atcelt"
            onDispose { picker.setOnDismissListener(null); picker.dismiss() }
        }
    }
}

@Composable
internal fun PromotionCatalogStationDialog(
    brand: String,
    stations: List<StationDto>,
    selectedIds: Set<Long>,
    onDismiss: () -> Unit,
    onSelect: (Set<Long>) -> Unit
) {
    var query by remember(brand) { mutableStateOf("") }
    var draft by remember(brand, selectedIds) { mutableStateOf(selectedIds) }
    var wholeNetwork by remember(brand, selectedIds) { mutableStateOf(selectedIds.isEmpty()) }
    val validIds = stations.map { it.id }.toSet()
    val matches = stations.filter { matchesStationSearch(it, query) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Izvēlēties DUS") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(brand, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = wholeNetwork, onClick = { wholeNetwork = true })
                    Text("Visā DUS tīklā")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !wholeNetwork, onClick = { wholeNetwork = false })
                    Text("Atsevišķās DUS")
                }
                if (!wholeNetwork) {
                    OutlinedTextField(value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("Nosaukums vai adrese") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Izvēlētas DUS: ${draft.size}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { draft = emptySet() }, enabled = draft.isNotEmpty()) { Text("Notīrīt") }
                    }
                    if (!validIds.containsAll(draft)) Text("Noņemiet nepieejamās DUS un izvēlieties no saraksta.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    if (matches.isEmpty()) Text("Nav atrasta neviena DUS.", style = MaterialTheme.typography.bodySmall)
                    else LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(matches, key = { it.id }) { station ->
                            Row(Modifier.fillMaxWidth().clickable {
                                draft = if (station.id in draft) draft - station.id else draft + station.id
                            }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = station.id in draft, onCheckedChange = null)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(station.name, fontWeight = FontWeight.SemiBold)
                                    Text(station.address.orEmpty(), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(if (wholeNetwork) emptySet() else draft) },
                enabled = wholeNetwork || (draft.isNotEmpty() && validIds.containsAll(draft))) { Text("Apstiprināt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Atcelt") } }
    )
}
