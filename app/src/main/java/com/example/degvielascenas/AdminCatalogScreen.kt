package com.example.degvielascenas

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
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

data class CatalogFuelInput(val fuelTypeId: Long, val displayName: String, val price: BigDecimal)
data class CatalogStationInput(val name: String, val brand: String, val address: String,
    val latitude: Double, val longitude: Double, val fuels: List<CatalogFuelInput>)
data class CatalogPromotionInput(val title: String, val brand: String, val category: String,
    val description: String?, val validUntil: String?, val active: Boolean)

private fun catalogError(e: Exception): String = when ((e as? HttpException)?.code()) {
    400 -> "Pārbaudiet ievadītos datus."
    401 -> "Sesija nav derīga. Pieslēdzieties vēlreiz."
    403 -> "Jums nav tiesību veikt šo darbību."
    404 -> "Ieraksts nav atrasts."
    409 -> "Šāda DUS jau pastāv."
    else -> "Neizdevās izpildīt pieprasījumu. (${(e as? HttpException)?.code() ?: "savienojums"})"
}

@Composable
fun AdminCatalogScreen(promotionsMode: Boolean, onBack: () -> Unit) {
    val api = ApiClient.stationApi
    val scope = rememberCoroutineScope()
    var stationList by remember { mutableStateOf(emptyList<StationDto>()) }
    var promotionList by remember { mutableStateOf(emptyList<PromotionDto>()) }
    var types by remember { mutableStateOf(emptyList<FuelTypeDto>()) }
    var search by remember { mutableStateOf("") }
    var revision by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var station by remember { mutableStateOf<StationDto?>(null) }
    var promotion by remember { mutableStateOf<PromotionDto?>(null) }
    var delete by remember { mutableStateOf<PromotionDto?>(null) }
    val title = if (promotionsMode) "Akciju pārvaldība" else "DUS pārvaldība"
    LaunchedEffect(revision) {
        loading = true; error = null
        try {
            if (promotionsMode) promotionList = api.catalogPromotions()
            else { stationList = api.getStations(); types = api.catalogFuelTypes() }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = catalogError(e) }
        finally { loading = false }
    }
    fun back() { if (!busy) { if (editing) { editing = false; error = null } else onBack() } }
    BackHandler(enabled = true) { back() }
    fun submit(closeEditor: Boolean = true, action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null; message = null
        scope.launch {
            try {
                action(); if (closeEditor) editing = false; delete = null; message = "Izmaiņas saglabātas."; revision++
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                error = if (!closeEditor && (e as? HttpException)?.code() == 409)
                    "Degvielas piedāvājums jau pastāv, ir mainīts vai to nevar deaktivizēt. Atjaunojiet datus."
                else catalogError(e)
                delete = null
            }
            finally { busy = false }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        CatalogBackButton(if (editing) title else "Profils", { back() }, !busy)
        Text(if (editing) {
            if (promotionsMode) { if (promotion == null) "Jauna akcija" else "Rediģēt akciju" }
            else { if (station == null) "Pievienot DUS" else "Rediģēt DUS" }
        } else title, style = MaterialTheme.typography.headlineSmall)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp)) }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (busy || loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
        if (editing) {
            if (promotionsMode) CatalogPromotionForm(promotion, !busy) { request ->
                val id = promotion?.id
                submit { if (id == null) api.catalogCreatePromotion(request) else api.catalogEditPromotion(id, request) }
            } else CatalogStationForm(station, types, !busy, revision, { action -> submit(false, action) }) { request ->
                val id = station?.id
                submit { if (id == null) { api.catalogCreateStation(request) } else { api.catalogEditStation(id, request) }; Unit }
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text(if (promotionsMode) "Visas akcijas" else "Degvielas uzpildes stacijas")
                    Text(if (promotionsMode) promotionList.size.toString() else stationList.size.toString(), style = MaterialTheme.typography.headlineMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            CatalogField(search, { search = it }, "Meklēt", !busy)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { revision++ }, enabled = !busy && !loading, modifier = Modifier.weight(1f)) { Text("Atjaunot") }
                Button(onClick = { station = null; promotion = null; error = null; message = null; editing = true },
                    enabled = !busy && !loading && error == null && (promotionsMode || types.isNotEmpty()), modifier = Modifier.weight(1f)) {
                    Text(if (promotionsMode) "+ Jauna akcija" else "+ Jauna DUS")
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (promotionsMode) {
                    val rows = promotionList.filter { (it.title + " " + it.brand).contains(search.trim(), true) }
                    if (rows.isEmpty() && !loading) item { Text("Nav ierakstu") }
                    items(rows, key = { it.id }) { p ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium)
                                Text(p.brand + " · " + (if (p.active) "Aktīva" else "Neaktīva"), style = MaterialTheme.typography.bodySmall)
                                p.validUntil?.let { Text("Derīga līdz: $it") }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !busy, onClick = { promotion = p; editing = true; error = null; message = null }) { Text("Rediģēt") }
                                    TextButton(enabled = !busy, onClick = { delete = p }) { Text("Dzēst", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                } else {
                    val rows = stationList.filter { (it.name + " " + it.brand.orEmpty() + " " + it.address.orEmpty()).contains(search.trim(), true) }.sortedBy { it.name }
                    if (rows.isEmpty() && !loading) item { Text("Nav ierakstu") }
                    items(rows, key = { it.id }) { s ->
                        ElevatedCard(onClick = { station = s; editing = true; error = null; message = null }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text(s.name, style = MaterialTheme.typography.titleMedium); Text(s.address.orEmpty(), style = MaterialTheme.typography.bodySmall) }
                                Text("›", style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
            }
        }
    }
    delete?.let { p ->
        AlertDialog(onDismissRequest = { if (!busy) delete = null }, title = { Text("Dzēst akciju?") },
            text = { Text("${p.title}\nAkcija tiks noņemta arī no lietotāju izlases. Darbību vēsture saglabāsies.") },
            confirmButton = { TextButton(enabled = !busy, onClick = { submit { api.catalogDeletePromotion(p.id) } }) { Text("Dzēst", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { delete = null }) { Text("Atcelt") } })
    }
}

@Composable
private fun CatalogField(value: String, change: (String) -> Unit, label: String, enabled: Boolean,
                         keyboard: KeyboardType = KeyboardType.Text, single: Boolean = true) {
    OutlinedTextField(value = value, onValueChange = change, label = { Text(label) }, enabled = enabled,
        modifier = Modifier.fillMaxWidth(), singleLine = single, keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

private data class FuelDraft(val type: FuelTypeDto, val name: String, val price: String)
@Composable
private fun CatalogStationForm(station: StationDto?, types: List<FuelTypeDto>, enabled: Boolean, revision: Int,
    manageFuel: (suspend () -> Unit) -> Unit, save: (CatalogStationInput) -> Unit) {
    var name by remember(station?.id) { mutableStateOf(station?.name.orEmpty()) }
    var brand by remember(station?.id) { mutableStateOf(station?.brand.orEmpty()) }
    var address by remember(station?.id) { mutableStateOf(station?.address.orEmpty()) }
    var lat by remember(station?.id) { mutableStateOf(station?.latitude?.toString().orEmpty()) }
    var lon by remember(station?.id) { mutableStateOf(station?.longitude?.toString().orEmpty()) }
    var drafts by remember { mutableStateOf(emptyList<FuelDraft>()) }
    var menu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CatalogField(name, { name = it }, "DUS nosaukums", enabled)
        CatalogField(brand, { brand = it }, "DUS tīkls", enabled)
        CatalogField(address, { address = it }, "Adrese", enabled)
        CatalogField(lat, { lat = it }, "Ģeogrāfiskais platums", enabled, KeyboardType.Text)
        CatalogField(lon, { lon = it }, "Ģeogrāfiskais garums", enabled, KeyboardType.Text)
        if (station == null) {
            Text("Degvielas veidi un sākotnējās cenas", style = MaterialTheme.typography.titleMedium)
            Text("Izvēlieties degvielas veidu un norādiet tā nosaukumu uz cenu tablo.", style = MaterialTheme.typography.bodySmall)
            Box {
                OutlinedButton(onClick = { menu = true }, enabled = enabled) { Text("+ Pievienot degvielas veidu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    types.filter { type -> drafts.none { it.type.id == type.id } }.forEach { type -> DropdownMenuItem(text = { Text(type.name + " (" + type.code + ")") }, onClick = { drafts = drafts + FuelDraft(type, type.name, ""); menu = false }) }
                }
            }
            drafts.forEachIndexed { index, draft ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text(draft.type.name, modifier = Modifier.weight(1f)); TextButton(enabled = enabled, onClick = { drafts = drafts.filterIndexed { i, _ -> i != index } }) { Text("Noņemt") } }
                        CatalogField(draft.name, { v -> drafts = drafts.mapIndexed { i, d -> if (i == index) d.copy(name = v) else d } }, "Degvielas nosaukums", enabled)
                        CatalogField(draft.price, { v -> drafts = drafts.mapIndexed { i, d -> if (i == index) d.copy(price = v) else d } }, "Cena (EUR/l)", enabled, KeyboardType.Decimal)
                    }
                }
            }
        } else {
            AdminStationFuelEditor(station.id, types, enabled, revision, manageFuel)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
            val x = lat.trim().replace(',', '.').toDoubleOrNull(); val y = lon.trim().replace(',', '.').toDoubleOrNull()
            val fuels = drafts.mapNotNull { d ->
                val p = d.price.trim().replace(',', '.').toBigDecimalOrNull()
                if (p == null || p.scale() > 3 || p < BigDecimal("0.300") || p > BigDecimal("5.000") || d.name.isBlank()) null
                else CatalogFuelInput(d.type.id, d.name.trim(), p)
            }
            error = when {
                name.isBlank() || brand.isBlank() || address.isBlank() -> "Aizpildiet visus obligātos laukus."
                x == null || y == null || !x.isFinite() || !y.isFinite() || x !in -90.0..90.0 || y !in -180.0..180.0 -> "Ievadiet korektas koordinātas."
                station == null && (fuels.isEmpty() || fuels.size != drafts.size) -> "Norādiet degvielas veidus un korektas cenas (0.300–5.000)."
                else -> null
            }
            if (error == null && x != null && y != null) save(CatalogStationInput(name.trim(), brand.trim(), address.trim(), x, y, fuels))
        }) { Text("Saglabāt DUS") }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CatalogPromotionForm(promotion: PromotionDto?, enabled: Boolean, save: (CatalogPromotionInput) -> Unit) {
    var title by remember(promotion?.id) { mutableStateOf(promotion?.title.orEmpty()) }
    var brand by remember(promotion?.id) { mutableStateOf(promotion?.brand.orEmpty()) }
    var category by remember(promotion?.id) { mutableStateOf(promotion?.category ?: "DEGVIELA") }
    var desc by remember(promotion?.id) { mutableStateOf(promotion?.description.orEmpty()) }
    var until by remember(promotion?.id) { mutableStateOf(promotion?.validUntil.orEmpty()) }
    var active by remember(promotion?.id) { mutableStateOf(promotion?.active ?: true) }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val categories = mapOf("DEGVIELA" to "Degviela", "VEIKALS" to "Veikals", "AUTOMAZGATAVA" to "Automazgātava")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CatalogField(title, { title = it }, "Akcijas nosaukums", enabled)
        CatalogField(brand, { brand = it }, "DUS tīkls", enabled)
        Box {
            OutlinedButton(onClick = { menu = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Kategorija: " + (categories[category] ?: category) + " ▾") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) { categories.forEach { (code, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { category = code; menu = false }) } }
        }
        CatalogField(desc, { desc = it }, "Apraksts (neobligāts)", enabled, single = false)
        CatalogField(until, { until = it }, "Derīga līdz (GGGG-MM-DD, neobligāts)", enabled)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Aktīva akcija", Modifier.weight(1f)); Switch(checked = active, onCheckedChange = { active = it }, enabled = enabled)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
            error = when {
                title.isBlank() || brand.isBlank() || category !in categories -> "Aizpildiet obligātos laukus."
                until.isNotBlank() && !Regex("\\d{4}-\\d{2}-\\d{2}").matches(until.trim()) -> "Ievadiet datumu formātā GGGG-MM-DD."
                else -> null
            }
            if (error == null) confirm = true
        }) { Text("Saglabāt akciju") }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Saglabāt akciju?") }, text = { Text(title) },
        confirmButton = { TextButton(onClick = { confirm = false; save(CatalogPromotionInput(title.trim(), brand.trim(), category, desc.trim().ifBlank { null }, until.trim().ifBlank { null }, active)) }) { Text("Apstiprināt") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Atcelt") } })
}

@Composable
private fun CatalogBackButton(label: String, onBack: () -> Unit, enabled: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = enabled) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Atpakaļ")
        }
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}
