package com.example.degvielascenas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.math.BigDecimal
import java.util.Locale

data class AdminPriceCorrection(val price: BigDecimal, val expectedPrice: BigDecimal, val confirmed: Boolean)

private fun adminPriceText(price: Double) = String.format(Locale.US, "%.3f", price)
private fun adminPriceError(e: Exception) = when ((e as? HttpException)?.code()) {
    400 -> "Ievadiet citu korektu cenu (0.300–5.000 EUR/l)."
    401 -> "Sesija nav derīga. Pieslēdzieties vēlreiz."
    403 -> "Jums nav tiesību veikt šo darbību."
    404 -> "DUS vai degvielas cena nav atrasta."
    409 -> "Cena jau ir mainīta. Atjaunojiet datus un mēģiniet vēlreiz."
    else -> "Neizdevās izpildīt pieprasījumu. (${(e as? HttpException)?.code() ?: "savienojums"})"
}
private fun parseAdminPrice(value: String): BigDecimal? {
    val normalized = value.trim().replace(',', '.')
    if (!Regex("[0-9]+(\\.[0-9]{1,3})?").matches(normalized)) return null
    val number = normalized.toBigDecimalOrNull() ?: return null
    return if (number >= BigDecimal("0.300") && number <= BigDecimal("5.000")) number else null
}

@Composable
fun AdminPriceScreen(onBack: () -> Unit) {
    val api = ApiClient.stationApi
    val scope = rememberCoroutineScope()
    var stations by remember { mutableStateOf(emptyList<StationDto>()) }
    var selected by remember { mutableStateOf<StationDto?>(null) }
    var prices by remember { mutableStateOf(emptyList<CurrentPriceDto>()) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CurrentPriceDto?>(null) }
    var input by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val activeStation = selected
    LaunchedEffect(activeStation?.id, reload) {
        loading = true
        error = null
        try {
            if (activeStation == null) stations = api.getStations().sortedBy { it.name.lowercase() }
            else { prices = emptyList(); prices = api.getStationPrices(activeStation.id).sortedBy { it.stationFuel.displayName } }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = adminPriceError(e) }
        finally { loading = false }
    }
    fun back() {
        if (saving) return
        if (confirm) confirm = false
        else if (editing != null) editing = null
        else if (selected != null) { selected = null; prices = emptyList(); success = false; error = null }
        else onBack()
    }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { back() }, enabled = !saving) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Atpakaļ")
            }
            Text(if (activeStation == null) "Profils" else "Cenu pārvaldība", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { reload++; success = false }, enabled = !loading && !saving) { Text("Atjaunot") }
        }
        Text("Cenu pārvaldība", style = MaterialTheme.typography.headlineSmall)
        Text(if (activeStation == null) "Izvēlieties degvielas uzpildes staciju." else "Izvēlieties cenu, kuru vēlaties labot.")
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (success) Text("Degvielas cena veiksmīgi atjaunināta.", color = MaterialTheme.colorScheme.primary)
        if (activeStation == null) {
            OutlinedTextField(query, { query = it }, label = { Text("Meklēt DUS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val rows = stations.filter { (it.name + " " + it.address.orEmpty() + " " + it.brand.orEmpty()).contains(query.trim(), true) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (rows.isEmpty() && !loading && error == null) item { Text("Degvielas uzpildes stacijas nav atrastas.") }
                items(rows, key = { it.id }) { station ->
                    ElevatedCard(onClick = { selected = station; success = false; prices = emptyList() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(station.name, style = MaterialTheme.typography.titleMedium)
                                Text(station.address.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            }
                            Text("›", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
        } else {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text(activeStation.name, style = MaterialTheme.typography.titleLarge)
                    Text(activeStation.address.orEmpty())
                    Text("Aktuālās degvielas cenas", style = MaterialTheme.typography.bodySmall)
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (prices.isEmpty() && !loading && error == null) item { Text("Nav pieejamu cenu datu.") }
                items(prices, key = { it.stationFuel.id }) { row ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.stationFuel.displayName, style = MaterialTheme.typography.titleMedium)
                            Text("${adminPriceText(row.price)} €/l", style = MaterialTheme.typography.headlineSmall)
                            Text("Atjaunināts: ${row.updatedAt.replace('T', ' ').take(19)}", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { editing = row; input = adminPriceText(row.price); success = false }, enabled = !loading && !saving && error == null, modifier = Modifier.fillMaxWidth()) { Text("Labot cenu") }
                        }
                    }
                }
            }
        }
    }
    val row = editing
    if (row != null && activeStation != null) {
        val next = parseAdminPrice(input)
        val old = BigDecimal.valueOf(row.price)
        val valid = next != null && next.compareTo(old) != 0
        if (!confirm) AlertDialog(onDismissRequest = { editing = null }, title = { Text("Labot cenu") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.stationFuel.displayName)
                Text("Pašreizējā cena: ${adminPriceText(row.price)} €/l")
                OutlinedTextField(input, { input = it }, label = { Text("Jaunā cena (€/l)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, isError = next == null)
                Text("0.300–5.000 EUR/l; līdz 3 cipariem aiz komata.", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(onClick = { confirm = true }, enabled = valid) { Text("Turpināt") } }, dismissButton = { TextButton(onClick = { editing = null }) { Text("Atcelt") } })
        else AlertDialog(onDismissRequest = { if (!saving) confirm = false }, title = { Text("Apstiprināt cenas labojumu?") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(activeStation.name)
                Text(row.stationFuel.displayName)
                Text("${adminPriceText(row.price)} → ${next?.setScale(3)?.toPlainString()} €/l", style = MaterialTheme.typography.titleLarge)
                Text("Labojums tiks saglabāts cenu vēsturē.")
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }, confirmButton = { TextButton(enabled = valid && !saving, onClick = {
            val value = next ?: return@TextButton
            if (!saving) {
                saving = true; error = null
                scope.launch {
                    try {
                        api.adminCorrectPrice(activeStation.id, row.stationFuel.id, AdminPriceCorrection(value, old, true))
                        success = true; reload++
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = adminPriceError(e) }
                    finally { saving = false; confirm = false; editing = null }
                }
            }
        }) { Text("Apstiprināt") } }, dismissButton = { TextButton(enabled = !saving, onClick = { confirm = false }) { Text("Atcelt") } })
    }
}
