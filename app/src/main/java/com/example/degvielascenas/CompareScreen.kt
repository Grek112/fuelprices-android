package com.example.degvielascenas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

private val compareGreen = Color(0xFF087E48)
private val compareBackground = Color(0xFFF8FAF9)
private val compareBorder = Color(0xFFE7EAE8)
private val compareTextMuted = Color(0xFF6D7672)

private data class FuelChoice(val code: String, val label: String)

private data class ComparisonRow(
    val station: StationDto,
    val displayName: String,
    val pricePerLiter: Double,
    val distanceKm: Double?,
    val fuelCost: Double,
    val tripCost: Double?,
    val totalCost: Double
)

private fun money(amount: Double): String =
    String.format(Locale.forLanguageTag("lv-LV"), "%.2f €", amount)

private fun literPrice(amount: Double): String =
    String.format(Locale.US, "%.3f €", amount)

private fun distanceLabel(km: Double): String =
    if (km < 1.0) "${(km * 1000).toInt()} m"
    else String.format(Locale.forLanguageTag("lv-LV"), "%.1f km", km)

private fun fuelLabel(code: String): String = when (code) {
    "PETROL_95" -> "95 benzīns"
    "PETROL_98" -> "98 benzīns"
    "DIESEL" -> "Dīzelis"
    "LPG" -> "Autogāze (LPG)"
    "E85" -> "E85 (bioetanols)"
    "NESTE_PRO_DIESEL" -> "Neste ProDiesel"
    "NESTE_MY_DIESEL" -> "Neste MY Diesel"
    "CK_MILES_PLUS_DIESEL" -> "Circle K miles+ Diesel"
    "CK_XTL_DIESEL" -> "Circle K miles+ XTL"
    "VIADA_D_MULTI_FX" -> "VIADA D Multi FX"
    "CNG" -> "CNG (kg)"
    else -> code.replace('_', ' ')
}

private fun openRoute(context: android.content.Context, station: StationDto) {
    val uri = Uri.parse(
        "https://www.google.com/maps/dir/?api=1&destination=" +
            "${station.latitude},${station.longitude}&travelmode=driving"
    )
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
}

@Composable
fun CompareScreen() {
    val context = LocalContext.current
    val gpsClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }

    var stations by remember { mutableStateOf<List<StationDto>>(emptyList()) }
    var stationPrices by remember {
        mutableStateOf<Map<Long, List<CurrentPriceDto>>>(emptyMap())
    }
    var loading by remember { mutableStateOf(true) }
    var loadingError by remember { mutableStateOf<String?>(null) }
    var failedPriceRequests by remember { mutableStateOf(0) }
    var reloadVersion by remember { mutableStateOf(0) }

    var userLocation by remember { mutableStateOf<Location?>(null) }
    var gpsMessage by remember { mutableStateOf("GPS atrašanās vieta nav noteikta") }

    var selectedFuel by rememberSaveable { mutableStateOf("PETROL_95") }
    var litersInput by rememberSaveable { mutableStateOf("40") }
    var consumptionInput by rememberSaveable { mutableStateOf("7.2") }
    var sortBy by rememberSaveable { mutableStateOf("TOTAL") }
    var nearbyOnly by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var fuelMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var filterDialogOpen by remember { mutableStateOf(false) }
    var selectedBrands by remember { mutableStateOf<Set<String>>(emptySet()) }
    var searchText by rememberSaveable { mutableStateOf("") }

    fun updateGps() {
        val fineAllowed = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseAllowed = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineAllowed && !coarseAllowed) {
            userLocation = null
            gpsMessage = "Atļaujiet atrašanās vietu sadaļā Karte"
            return
        }

        gpsMessage = "Nosaka atrašanās vietu..."
        gpsClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            CancellationTokenSource().token
        ).addOnSuccessListener { location ->
            if (location != null && location.hasAccuracy() && location.accuracy <= 100f) {
                userLocation = location
                gpsMessage = "GPS noteikts · precizitāte ${location.accuracy.toInt()} m"
            } else {
                userLocation = null
                gpsMessage = "Neizdevās iegūt precīzu GPS"
            }
        }.addOnFailureListener {
            userLocation = null
            gpsMessage = "Neizdevās noteikt atrašanās vietu"
        }
    }

    LaunchedEffect(Unit) { updateGps() }

    LaunchedEffect(reloadVersion) {
        loading = true
        loadingError = null
        try {
            val loadedStations = ApiClient.stationApi.getStations()
            val semaphore = Semaphore(6)
            val loadedResults = coroutineScope {
                loadedStations.map { station ->
                    async {
                        val list: List<CurrentPriceDto>? = try {
                            semaphore.withPermit {
                                ApiClient.stationApi.getStationPrices(station.id)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        station.id to list
                    }
                }.awaitAll()
            }
            stations = loadedStations
            stationPrices = loadedResults.mapNotNull { (id, list) ->
                list?.let { id to it }
            }.toMap()
            failedPriceRequests = loadedResults.count { it.second == null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadingError = stationLoadErrorMessage(e)
        } finally {
            loading = false
        }
    }

    val fuelChoices = remember(stationPrices) {
        val codes = stationPrices.values.flatten()
            .map { it.stationFuel.fuelType.code }
            .distinct()
        val priority = listOf(
            "PETROL_95", "PETROL_98", "DIESEL", "LPG", "E85",
            "NESTE_PRO_DIESEL", "NESTE_MY_DIESEL",
            "CK_MILES_PLUS_DIESEL", "CK_XTL_DIESEL", "VIADA_D_MULTI_FX"
        )
        codes.sortedWith(compareBy<String> {
            val index = priority.indexOf(it)
            if (index >= 0) index else priority.size
        }.thenBy { it }).map { FuelChoice(it, fuelLabel(it)) }
    }

    val allBrands = remember(stations) {
        stations.mapNotNull { it.brand?.trim()?.takeIf(String::isNotBlank) }
            .distinct()
            .sorted()
    }

    val liters = litersInput.replace(',', '.').toDoubleOrNull()
    val consumption = consumptionInput.replace(',', '.').toDoubleOrNull()
    val validLiters = liters != null && liters.isFinite() && liters > 0 && liters <= 500
    val validConsumption = consumption != null && consumption.isFinite() &&
        consumption > 0 && consumption <= 40

    val results = remember(
        stations, stationPrices, selectedFuel, liters, consumption,
        userLocation, nearbyOnly, selectedBrands, sortBy, searchText
    ) {
        if (!validLiters) {
            emptyList()
        } else {
            val selectedVolume = liters!!
            val matches = stations.mapNotNull { station ->
                if (!matchesStationSearch(station, searchText) ||
                    (selectedBrands.isNotEmpty() && station.brand?.trim() !in selectedBrands)) {
                    return@mapNotNull null
                }
                val current = stationPrices[station.id].orEmpty()
                    .filter {
                        it.stationFuel.fuelType.code == selectedFuel &&
                            it.price.isFinite() && it.price > 0
                    }
                    .minByOrNull { it.price }
                    ?: return@mapNotNull null

                val distanceKm = userLocation?.let { location ->
                    val meters = FloatArray(1)
                    Location.distanceBetween(
                        location.latitude, location.longitude,
                        station.latitude, station.longitude, meters
                    )
                    meters[0].toDouble() / 1000.0
                }
                val fuelCost = selectedVolume * current.price
                // Tikai aptuvens turp-atpakaļ attālums pa taisni, nevis reāls ceļš.
                val tripCost = if (distanceKm != null && validConsumption) {
                    (distanceKm * 2.0 / 100.0) * consumption!! * current.price
                } else null

                ComparisonRow(
                    station = station,
                    displayName = current.stationFuel.displayName,
                    pricePerLiter = current.price,
                    distanceKm = distanceKm,
                    fuelCost = fuelCost,
                    tripCost = tripCost,
                    totalCost = fuelCost + (tripCost ?: 0.0)
                )
            }.filter {
                !nearbyOnly || (it.distanceKm != null && it.distanceKm <= 5.0)
            }
            when (sortBy) {
                "PRICE" -> matches.sortedWith(
                    compareBy<ComparisonRow> { it.pricePerLiter }.thenBy { it.totalCost }
                )
                "DISTANCE" -> matches.sortedWith(
                    compareBy<ComparisonRow> {
                        it.distanceKm ?: Double.POSITIVE_INFINITY
                    }.thenBy { it.pricePerLiter }
                )
                else -> matches.sortedBy { it.totalCost }
            }
        }
    }

    val cheapest = results.minByOrNull { it.totalCost }
    val mostExpensive = results.maxByOrNull { it.totalCost }
    val saving = if (cheapest != null && mostExpensive != null) {
        (mostExpensive.totalCost - cheapest.totalCost).coerceAtLeast(0.0)
    } else 0.0
    val chosenFuelLabel = fuelChoices.firstOrNull { it.code == selectedFuel }?.label
        ?: fuelLabel(selectedFuel)
    val shownResults = if (showAll) results else results.take(5)

    if (filterDialogOpen) {
        AlertDialog(
            onDismissRequest = { filterDialogOpen = false },
            title = { Text("Filtri pēc DUS tīkla") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 350.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "Ja nekas nav izvēlēts, tiek rādīti visi tīkli.",
                        style = MaterialTheme.typography.bodySmall,
                        color = compareTextMuted
                    )
                    allBrands.forEach { brand ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = brand in selectedBrands,
                                onCheckedChange = { checked ->
                                    selectedBrands = if (checked) {
                                        selectedBrands + brand
                                    } else {
                                        selectedBrands - brand
                                    }
                                    showAll = false
                                }
                            )
                            Text(brand)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { filterDialogOpen = false }) {
                    Text("Gatavs")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedBrands = emptySet()
                    showAll = false
                    filterDialogOpen = false
                }) { Text("Notīrīt") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(compareBackground),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "Salīdzināt",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF17201C)
                )
                Text(
                    "Aprēķini aptuveno ietaupījumu savam braucienam",
                    style = MaterialTheme.typography.bodySmall,
                    color = compareTextMuted
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, compareBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Degvielas veids",
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold
                        )
                        Box {
                            OutlinedButton(onClick = { fuelMenuOpen = true }) {
                                Text(chosenFuelLabel, maxLines = 1)
                                Spacer(Modifier.width(6.dp))
                                Text("▾")
                            }
                            DropdownMenu(
                                expanded = fuelMenuOpen,
                                onDismissRequest = { fuelMenuOpen = false },
                                modifier = Modifier.heightIn(max = 340.dp)
                            ) {
                                fuelChoices.forEach { choice ->
                                    DropdownMenuItem(
                                        text = { Text(choice.label) },
                                        onClick = {
                                            selectedFuel = choice.code
                                            showAll = false
                                            fuelMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = consumptionInput,
                            onValueChange = { consumptionInput = it },
                            label = { Text("Patēriņš") },
                            suffix = { Text("L/100 km", style = MaterialTheme.typography.labelSmall) },
                            isError = !validConsumption,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            value = litersInput,
                            onValueChange = { litersInput = it },
                            label = { Text("Daudzums") },
                            suffix = { Text("L") },
                            isError = !validLiters,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    if (!validLiters || !validConsumption) {
                        Text(
                            "Ievadi derīgus skaitļus: daudzums 0–500 L, patēriņš 0–40 L/100 km.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (selectedFuel == "E85") {
                        Text(
                            "E85: pārbaudi auto saderību un ievadi šai degvielai atbilstošu patēriņu.",
                            color = compareTextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            gpsMessage,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = compareTextMuted
                        )
                        TextButton(onClick = { updateGps() }) { Text("Atjaunot GPS") }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it; showAll = false },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Meklēt DUS vai adresi") },
                singleLine = true,
                trailingIcon = if (searchText.isNotEmpty()) {
                    { TextButton(onClick = { searchText = ""; showAll = false }) { Text("✕") } }
                } else null
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    FilledTonalButton(onClick = { sortMenuOpen = true }) {
                        Text(
                            when (sortBy) {
                                "PRICE" -> "Cena par litru ▾"
                                "DISTANCE" -> "Attālums ▾"
                                else -> "Kopējās izmaksas ▾"
                            }
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false }
                    ) {
                        listOf(
                            "TOTAL" to "Kopējās izmaksas",
                            "PRICE" to "Cena par litru",
                            "DISTANCE" to "Attālums"
                        ).forEach { (code, name) ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                enabled = code != "DISTANCE" || userLocation != null,
                                onClick = {
                                    sortBy = code
                                    showAll = false
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
                FilterChip(
                    selected = nearbyOnly,
                    onClick = { nearbyOnly = !nearbyOnly; showAll = false },
                    enabled = userLocation != null,
                    label = { Text("Tuvumā · 5 km") }
                )
                OutlinedButton(onClick = { filterDialogOpen = true }) {
                    Text("Filtri${if (selectedBrands.isEmpty()) "" else " (${selectedBrands.size})"}")
                }
                OutlinedButton(onClick = { reloadVersion += 1 }) {
                    Text("Atjaunot")
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "Rezultāti tuvumā",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "${results.size} no ${stations.size} DUS",
                    style = MaterialTheme.typography.labelSmall,
                    color = compareTextMuted
                )
            }
            Text(
                if (userLocation != null) {
                    "Ceļa izmaksas ir aptuvenas: aprēķins pēc attāluma taisnā līnijā turp un atpakaļ."
                } else {
                    "Bez GPS salīdzinājumā ietverta tikai degvielas cena."
                },
                color = compareTextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            if (failedPriceRequests > 0) {
                Text(
                    "${failedPriceRequests} DUS cenas neizdevās ielādēt.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (loading) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }
        } else if (loadingError != null) {
            item {
                Text(loadingError.orEmpty(), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { reloadVersion += 1 }) { Text("Mēģināt vēlreiz") }
            }
        } else if (!validLiters) {
            item { Text("Ievadi derīgu degvielas daudzumu.") }
        } else if (results.isEmpty()) {
            item {
                Text(if (failedPriceRequests > 0) "Daļu cenu neizdevās ielādēt. Mēģiniet vēlreiz."
                    else "Nav atrasta neviena atbilstoša DUS ar norādīto degvielu un cenu.")
                TextButton(onClick = {
                    nearbyOnly = false
                    selectedBrands = emptySet()
                    searchText = ""
                    showAll = false
                }) { Text("Notīrīt filtrus") }
            }
        } else {
            itemsIndexed(
                items = shownResults,
                key = { _, row -> row.station.id }
            ) { index, row ->
                CompareStationCard(
                    rank = index + 1,
                    row = row,
                    best = row.station.id == cheapest?.station?.id,
                    onNavigate = { openRoute(context, row.station) }
                )
            }

            if (results.size > 5) {
                item {
                    OutlinedButton(
                        onClick = { showAll = !showAll },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (showAll) "Rādīt mazāk"
                            else "Rādīt visas ${results.size} DUS"
                        )
                    }
                }
            }

            if (cheapest != null && mostExpensive != null) {
                item {
                    SavingsSummary(
                        cheapest = cheapest,
                        mostExpensive = mostExpensive,
                        savings = saving,
                        hasLocation = userLocation != null
                    )
                }
            }
        }

        item {
            Text(
                "Daļa cenu ir demonstrācijas dati. Salīdzinājums nav aktuālu cenu garantija; " +
                    "pirms brauciena pārbaudi cenu DUS.",
                color = compareTextMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun BrandBadge(brand: String?) {
    val normalized = brand?.lowercase(Locale.ROOT).orEmpty()
    val (letter, color) = when {
        normalized.contains("circle") -> "K" to Color(0xFFDC2333)
        normalized.contains("neste") -> "N" to Color(0xFF005AA4)
        normalized.contains("vir") -> "V" to Color(0xFF008C53)
        normalized.contains("viada") -> "V" to Color(0xFFEA3333)
        normalized.contains("kool") -> "K" to Color(0xFF151B20)
        normalized.contains("strauj") -> "S" to Color(0xFF0D8B47)
        else -> "D" to Color(0xFF52645C)
    }
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CompareStationCard(
    rank: Int,
    row: ComparisonRow,
    best: Boolean,
    onNavigate: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(if (best) 1.5.dp else 1.dp, if (best) compareGreen else compareBorder),
        shape = RoundedCornerShape(15.dp)
    ) {
        Column {
            if (best) {
                Box(
                    modifier = Modifier.fillMaxWidth().background(compareGreen)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        "Labākais variants — vislētāk",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (!best) {
                    Box(
                        modifier = Modifier.size(23.dp)
                            .background(Color(0xFFF0F1F1), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$rank", style = MaterialTheme.typography.labelSmall)
                    }
                }
                BrandBadge(row.station.brand)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        row.station.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.distanceKm != null) {
                        Text(
                            "⌖ ${distanceLabel(row.distanceKm)}",
                            color = compareTextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        row.station.address.orEmpty(),
                        color = compareTextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        row.displayName,
                        color = compareTextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        literPrice(row.pricePerLiter),
                        color = compareGreen,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("€/L", color = compareTextMuted, style = MaterialTheme.typography.labelSmall)
                    Text(
                        money(row.totalCost),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("kopā", color = compareTextMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
            HorizontalDivider(color = compareBorder)
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Degviela ${money(row.fuelCost)}" +
                        (row.tripCost?.let { " · ceļš ~${money(it)}" } ?: ""),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = compareTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = onNavigate) { Text("Maršruts ›") }
            }
        }
    }
}

@Composable
private fun SavingsSummary(
    cheapest: ComparisonRow,
    mostExpensive: ComparisonRow,
    savings: Double,
    hasLocation: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE9F5ED)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Aptuvenais ietaupījums",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${cheapest.station.name} salīdzinājumā ar ${mostExpensive.station.name}",
                style = MaterialTheme.typography.bodySmall,
                color = compareTextMuted
            )
            HorizontalDivider(color = Color(0xFFD5E7DA))
            SummaryAmountRow("Degvielas izmaksas", cheapest.fuelCost, mostExpensive.fuelCost)
            if (hasLocation) {
                SummaryAmountRow(
                    "Aptuvenās ceļa izmaksas",
                    cheapest.tripCost ?: 0.0,
                    mostExpensive.tripCost ?: 0.0
                )
            }
            SummaryAmountRow("Kopējās izmaksas", cheapest.totalCost, mostExpensive.totalCost)
            HorizontalDivider(color = Color(0xFFD5E7DA))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Iespējamais ietaupījums",
                        color = compareGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tikai starp atlasītajiem variantiem",
                        style = MaterialTheme.typography.labelSmall,
                        color = compareTextMuted
                    )
                }
                Text(
                    money(savings),
                    color = compareGreen,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryAmountRow(title: String, cheapest: Double, expensive: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = compareTextMuted
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                money(cheapest),
                fontWeight = FontWeight.SemiBold,
                color = compareGreen,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "pret ${money(expensive)}",
                color = compareTextMuted,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
