package com.example.degvielascenas

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import com.google.android.gms.maps.model.LatLngBounds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.SystemClock
import com.google.android.gms.location.FusedLocationProviderClient
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import retrofit2.HttpException
import android.location.Location
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp

internal fun stationLoadErrorMessage(error: Exception): String = when (error) {
    is java.io.IOException -> "Nav savienojuma ar serveri."
    is HttpException -> "Servera kļūda (${error.code()})."
    else -> "Neizdevās ielādēt DUS datus."
}

private fun calculateDistanceMeters(
    userLatitude: Double,
    userLongitude: Double,
    stationLatitude: Double,
    stationLongitude: Double
): Float {

    val results = FloatArray(1)

    Location.distanceBetween(
        userLatitude,
        userLongitude,
        stationLatitude,
        stationLongitude,
        results
    )

    return results[0]
}
@Composable
fun MapScreen(
    isLoggedIn: Boolean,
    onLoginRequired: () -> Unit,
    favoriteStationIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    stationToOpenId: Long? = null,
    onStationOpened: () -> Unit = {}
) {

    val context = LocalContext.current

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    // -------------------------------------------------
    // STATIONS FROM BACKEND
    // -------------------------------------------------

    var stations by remember {
        mutableStateOf<List<StationDto>>(emptyList())
    }

    var stationPrices by remember {
        mutableStateOf<Map<Long, List<CurrentPriceDto>>>(emptyMap())
    }

    var stationFuels by remember {
        mutableStateOf<Map<Long, List<StationFuelDto>>>(emptyMap())
    }

    var selectedFuelCode by remember {
        mutableStateOf<String?>(null)
    }

    var searchText by remember { mutableStateOf("") }
    var selectedBrand by remember { mutableStateOf<String?>(null) }
    var catalogLoading by remember { mutableStateOf(true) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var failedFuelLoads by remember { mutableStateOf(0) }
    var catalogReload by remember { mutableStateOf(0) }
    val focusManager = LocalFocusManager.current
    var filterPanelHeightPx by remember { mutableStateOf(0) }
    val filterPanelHeight = with(LocalDensity.current) { filterPanelHeightPx.toDp() }

    val brands = remember(stations) {
        stations.mapNotNull { it.brand?.trim()?.takeIf(String::isNotBlank) }
            .distinct().sorted()
    }
    val visibleStations = remember(stations, stationFuels, selectedFuelCode, selectedBrand, searchText) {
        stations.filter { station ->
            matchesStationSearch(station, searchText) &&
                (selectedBrand == null || station.brand?.trim() == selectedBrand) &&
                (selectedFuelCode == null || stationFuels[station.id].orEmpty().any {
                    it.fuelType.code == selectedFuelCode
                })
        }
    }
    val hasFilters = searchText.isNotBlank() || selectedBrand != null || selectedFuelCode != null

    // Fuel options in "Citi" come from station_fuels, not a hardcoded list.
    // Only types assigned to at least one station appear in the menu.
    val otherFuelOptions = remember(stationFuels) {
        val labels = mapOf(
            "LPG" to "LPG (autogāze)",
            "E85" to "E85 (bioetanols)",
            "CNG" to "CNG",
            "NESTE_PRO_DIESEL" to "Neste ProDiesel",
            "NESTE_MY_DIESEL" to "Neste MY Renewable Diesel",
            "CK_MILES_PLUS_DIESEL" to "Circle K miles+ Diesel",
            "CK_XTL_DIESEL" to "Circle K miles+ XTL",
            "VIADA_D_MULTI_FX" to "VIADA D Multi FX",
            "PETROL_95_PREMIUM" to "95 premium",
            "PETROL_98_PREMIUM" to "98 premium",
            "DIESEL_PREMIUM" to "Premium dīzelis"
        )

        stationFuels.values.asSequence()
            .flatten()
            .map { it.fuelType }
            .distinctBy { it.code }
            .filter { type ->
                type.code !in setOf("PETROL_95", "PETROL_98", "DIESEL")
            }
            .map { type -> type.code to (labels[type.code] ?: type.name) }
            .sortedBy { (_, label) -> label.lowercase() }
            .toList()
    }

    // OCR is a separate full-screen editor for the station that was selected on the map.
    var ocrStation by remember { mutableStateOf<StationDto?>(null) }

    var selectedStation by remember {
        mutableStateOf<StationDto?>(null)
    }

    var selectedPrices by remember {
        mutableStateOf<List<CurrentPriceDto>>(emptyList())
    }

    var selectedPriceHistory by remember {
        mutableStateOf<List<PriceHistoryDto>>(emptyList())
    }

    var historyLoading by remember {
        mutableStateOf(false)
    }

    var historyError by remember {
        mutableStateOf<String?>(null)
    }

    var pricesLoading by remember {
        mutableStateOf(false)
    }

    var pricesError by remember {
        mutableStateOf<String?>(null)
    }

    var priceToEdit by remember {
        mutableStateOf<CurrentPriceDto?>(null)
    }

    var newPriceText by remember {
        mutableStateOf("")
    }

    var priceUpdateError by remember {
        mutableStateOf<String?>(null)
    }

    var userLatitude by remember {
        mutableStateOf<Double?>(null)
    }

    var userLongitude by remember {
        mutableStateOf<Double?>(null)
    }

    var userLocationAccuracy by remember {
        mutableStateOf<Float?>(null)
    }

    var locationValidationMessage by remember {
        mutableStateOf<String?>(null)
    }

    val coroutineScope = rememberCoroutineScope()

    // -------------------------------------------------
    // DEFAULT MAP POSITION - RIGA
    // -------------------------------------------------

    val riga = LatLng(
        56.9496,
        24.1052
    )

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            riga,
            12f
        )
    }

    // -------------------------------------------------
    // LOCATION PERMISSION
    // -------------------------------------------------

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->

            hasLocationPermission = granted
        }

    // Ask for GPS permission
    LaunchedEffect(Unit) {

        if (!hasLocationPermission) {
            permissionLauncher.launch(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    // -------------------------------------------------
    // LOAD STATIONS FROM SPRING BOOT
    // -------------------------------------------------

    LaunchedEffect(catalogReload) {
        catalogLoading = true
        catalogError = null
        failedFuelLoads = 0
        try {
            val loadedStations = ApiClient.stationApi.getStations()
            stations = loadedStations
            val semaphore = Semaphore(6)
            // Load the assortment first: filtering does not depend on prices.
            val fuels = coroutineScope {
                loadedStations.map { station ->
                    async {
                        val list = try {
                            semaphore.withPermit { ApiClient.stationApi.getStationFuels(station.id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("FuelApi", "Failed to load fuels for ${station.name}", e)
                            null
                        }
                        station.id to list
                    }
                }.awaitAll()
            }
            stationFuels = fuels.mapNotNull { (id, list) -> list?.let { id to it } }.toMap()
            failedFuelLoads = fuels.count { it.second == null }
            catalogLoading = false
            stationPrices = coroutineScope {
                loadedStations.map { station ->
                    async {
                        val list = try {
                            semaphore.withPermit { ApiClient.stationApi.getStationPrices(station.id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("FuelApi", "Failed to load prices for ${station.name}", e)
                            emptyList<CurrentPriceDto>()
                        }
                        station.id to list
                    }
                }.awaitAll().toMap()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FuelApi", "Failed to load stations", e)
            catalogError = stationLoadErrorMessage(e)
        } finally {
            catalogLoading = false
        }
    }

    LaunchedEffect(stations, stationToOpenId) {
        val requested = stations.firstOrNull { it.id == stationToOpenId }
        if (requested != null) {
            searchText = ""
            selectedBrand = null
            selectedFuelCode = null
            selectedStation = requested
            cameraPositionState.move(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(requested.latitude, requested.longitude), 15f
                )
            )
            onStationOpened()
        }
    }

    // -------------------------------------------------
    // GET CURRENT GPS LOCATION
    // -------------------------------------------------

    LaunchedEffect(hasLocationPermission) {

        if (hasLocationPermission) {

            try {

                val cancellationTokenSource =
                    CancellationTokenSource()

                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource.token
                )
                    .addOnSuccessListener { location ->
                        if (location != null) {

                            userLatitude = location.latitude
                            userLongitude = location.longitude
                            userLocationAccuracy = location.accuracy

                            Log.d(
                                "LocationCheck",
                                "lat=${location.latitude}, " +
                                        "lon=${location.longitude}, " +
                                        "accuracy=${location.accuracy}"
                            )

                            // Do not override a station explicitly opened from Izlase.
                            if (selectedStation == null && stationToOpenId == null) {
                                val userPosition = LatLng(
                                    location.latitude,
                                    location.longitude
                                )
                                cameraPositionState.move(
                                    CameraUpdateFactory.newLatLngZoom(
                                        userPosition,
                                        15f
                                    )
                                )
                            }
                        }
                    }

            } catch (e: SecurityException) {

                Log.e(
                    "GPS",
                    "Location permission error",
                    e
                )
            }
        }
    }

    // -------------------------------------------------
    // GOOGLE MAP SETTINGS
    // -------------------------------------------------

    val mapProperties = MapProperties(
        isMyLocationEnabled = hasLocationPermission
    )

    val mapUiSettings = MapUiSettings(
        myLocationButtonEnabled = hasLocationPermission,
        zoomControlsEnabled = true
    )

    // -------------------------------------------------
    // MAP
    // -------------------------------------------------
    LaunchedEffect(selectedStation?.id) {

        val station = selectedStation ?: return@LaunchedEffect

        pricesLoading = true
        pricesError = null
        selectedPrices = emptyList()

        try {

            selectedPrices =
                ApiClient.stationApi.getStationPrices(station.id)

            Log.d(
                "FuelApi",
                "Prices loaded for ${station.name}: ${selectedPrices.size}"
            )

        } catch (e: Exception) {

            Log.e(
                "FuelApi",
                "Failed to load prices",
                e
            )

            pricesError = e.message

        } finally {

            pricesLoading = false
        }
    }

    LaunchedEffect(selectedStation?.id) {

        val station = selectedStation

        if (station == null) {
            selectedPriceHistory = emptyList()
            return@LaunchedEffect
        }

        historyLoading = true
        historyError = null

        try {

            selectedPriceHistory =
                ApiClient.stationApi.getPriceHistory(station.id)

            Log.d(
                "FuelApi",
                "History loaded for ${station.name}: ${selectedPriceHistory.size}"
            )

        } catch (e: Exception) {

            Log.e(
                "FuelApi",
                "Failed to load price history",
                e
            )

            selectedPriceHistory = emptyList()
            historyError = "Neizdevās ielādēt cenu vēsturi"

        } finally {

            historyLoading = false
        }
    }

    fun showMatches() {
        focusManager.clearFocus()
        if (visibleStations.isEmpty()) return
        coroutineScope.launch {
            try {
                val update = if (visibleStations.size == 1) {
                    val station = visibleStations.first()
                    CameraUpdateFactory.newLatLngZoom(LatLng(station.latitude, station.longitude), 16f)
                } else {
                    val bounds = LatLngBounds.builder()
                    visibleStations.forEach { bounds.include(LatLng(it.latitude, it.longitude)) }
                    CameraUpdateFactory.newLatLngBounds(bounds.build(), 72)
                }
                cameraPositionState.animate(update)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FuelApi", "Could not fit search results", e)
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        val stationMarkerDetailLevel by remember(cameraPositionState) {
            derivedStateOf {
                val zoom = cameraPositionState.position.zoom
                when {
                    zoom < 12.5f -> 0
                    zoom < 14.5f -> 1
                    else -> 2
                }
            }
        }

        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = mapProperties,
            uiSettings = mapUiSettings,
            contentPadding = PaddingValues(top = if (filterPanelHeightPx > 0) filterPanelHeight else 144.dp)
        ) {

            visibleStations.forEach { station ->
                key(station.id) {

                    val selectedPrice =
                        selectedFuelCode?.let { fuelCode ->

                            stationPrices[station.id]
                                ?.firstOrNull { price ->
                                    price.stationFuel
                                        .fuelType
                                        .code == fuelCode
                                }
                        }

                    val markerPriceText =
                        selectedPrice?.let {
                            String.format(
                                "%.3f €",
                                it.price
                            )
                        }

                    StationMapMarker(
                        station = station,
                        detailLevel = stationMarkerDetailLevel,
                        priceText = markerPriceText,
                        onClick = {
                            selectedStation = station
                        }
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { filterPanelHeightPx = it.height }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val searchBackground = Color(0xFFF2F3F4)
                TextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Meklēt DUS vai adresi", maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (searchText.isNotEmpty()) {
                        { IconButton(onClick = { searchText = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Notīrīt meklējumu")
                        } }
                    } else null,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = searchBackground,
                        unfocusedContainerColor = searchBackground,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { showMatches() })
                )
                FuelFilterBar(
                    selectedFuelCode = selectedFuelCode,
                    otherFuelOptions = otherFuelOptions,
                    onFuelSelected = { code ->
                        selectedFuelCode = if (selectedFuelCode == code) null else code
                        focusManager.clearFocus()
                    },
                    onClearFilter = { selectedFuelCode = null },
                    modifier = Modifier.fillMaxWidth(),
                    embedded = true,
                    extraFilters = {
                        var brandMenuOpen by remember { mutableStateOf(false) }
                        Box {
                            FilterChip(
                                selected = selectedBrand != null,
                                onClick = { brandMenuOpen = true; focusManager.clearFocus() },
                                label = { Text(selectedBrand ?: "Tīkls ▾", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 90.dp)) }
                            )
                            DropdownMenu(expanded = brandMenuOpen, onDismissRequest = { brandMenuOpen = false }) {
                                DropdownMenuItem(text = { Text("Visi DUS tīkli") }, onClick = {
                                    selectedBrand = null; brandMenuOpen = false
                                })
                                brands.forEach { brand ->
                                    DropdownMenuItem(text = { Text(if (brand == selectedBrand) "✓ $brand" else brand) },
                                        onClick = { selectedBrand = brand; brandMenuOpen = false })
                                }
                            }
                        }
                    }
                )
                if (catalogLoading || catalogError != null || failedFuelLoads > 0 || hasFilters || visibleStations.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                catalogLoading -> "Ielādē DUS..."
                                catalogError != null -> catalogError.orEmpty()
                                failedFuelLoads > 0 -> "Neizdevās ielādēt daļu degvielas datu."
                                visibleStations.isEmpty() -> "Nav atrasta neviena atbilstoša DUS."
                                else -> "${visibleStations.size} DUS"
                            },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (!catalogLoading && (catalogError != null || failedFuelLoads > 0)) {
                            TextButton(onClick = { catalogReload++ }) { Text("Atkārtot") }
                        } else if (!catalogLoading && hasFilters && visibleStations.isNotEmpty()) {
                            TextButton(onClick = { showMatches() }) { Text("Rādīt") }
                        }
                        if (hasFilters) {
                            TextButton(onClick = {
                                searchText = ""
                                selectedBrand = null
                                selectedFuelCode = null
                                focusManager.clearFocus()
                            }) { Text("Notīrīt") }
                        }
                    }
                }
            }
        }
    }

    selectedStation?.let { station ->

        val distanceToStation =
            if (
                userLatitude != null &&
                userLongitude != null
            ) {

                calculateDistanceMeters(
                    userLatitude = userLatitude!!,
                    userLongitude = userLongitude!!,
                    stationLatitude = station.latitude,
                    stationLongitude = station.longitude
                )

            } else {
                null
            }

        StationDetailsSheet(
            station = station,
            isFavorite = station.id in favoriteStationIds,
            onToggleFavorite = { onToggleFavorite(station.id) },
            prices = selectedPrices,
            pricesLoading = pricesLoading,
            pricesError = pricesError,
            distanceMeters = distanceToStation,
            locationMessage = locationValidationMessage,
            priceHistory = selectedPriceHistory,
            historyLoading = historyLoading,
            historyError = historyError,

            onDismiss = {

                selectedStation = null
                locationValidationMessage = null
            },


            onUpdatePrice = { price ->

                if (!isLoggedIn) {
                    selectedStation = null
                    onLoginRequired()
                } else {

                    val lat = userLatitude
                    val lon = userLongitude
                    val accuracy = userLocationAccuracy

                    when {
                        lat == null || lon == null || accuracy == null -> {
                            locationValidationMessage =
                                "Neizdevās noteikt atrašanās vietu"
                        }

                        accuracy > 100f -> {
                            locationValidationMessage =
                                "Atrašanās vietas precizitāte nav pietiekama"
                        }

                        else -> {
                            val distance = calculateDistanceMeters(
                                userLatitude = lat,
                                userLongitude = lon,
                                stationLatitude = station.latitude,
                                stationLongitude = station.longitude
                            )

                            if (distance > 300f) {
                                locationValidationMessage =
                                    "Cenu var atjaunināt tikai atrodoties līdz 300 m no DUS"
                            } else {
                                locationValidationMessage = null
                                priceToEdit = price
                                newPriceText = price.price.toString()
                            }
                        }
                    }
                }
            },



            onOpenOcr = {
                if (!isLoggedIn) {
                    selectedStation = null
                    onLoginRequired()
                } else {
                    locationValidationMessage = null
                    ocrStation = station
                    selectedStation = null
                }
            },

            onRouteClick = {

                val uri =
                    android.net.Uri.parse(
                        "google.navigation:q=${station.latitude},${station.longitude}"
                    )

                val intent =
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        uri
                    )

                try {

                    context.startActivity(intent)

                } catch (e: Exception) {

                    val fallbackUri =
                        android.net.Uri.parse(
                            "geo:${station.latitude},${station.longitude}" +
                                    "?q=${station.latitude}," +
                                    "${station.longitude}" +
                                    "(${android.net.Uri.encode(station.name)})"
                        )

                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            fallbackUri
                        )
                    )
                }
            }
        )
    }

    if (priceToEdit != null) {

        androidx.compose.material3.AlertDialog(

            onDismissRequest = {
                priceToEdit = null
                priceUpdateError = null
            },

            title = {
                androidx.compose.material3.Text(
                    text = "Atjaunināt cenu"
                )
            },

            text = {

                androidx.compose.foundation.layout.Column {

                    androidx.compose.material3.Text(
                        text = priceToEdit!!.stationFuel.displayName
                    )

                    androidx.compose.foundation.layout.Spacer(
                        modifier = Modifier.height(12.dp)
                    )

                    androidx.compose.material3.OutlinedTextField(
                        value = newPriceText,

                        onValueChange = {
                            newPriceText = it
                        },

                        label = {
                            androidx.compose.material3.Text(
                                "Jaunā cena (€)"
                            )
                        },

                        singleLine = true
                    )

                    if (priceUpdateError != null) {

                        androidx.compose.foundation.layout.Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        androidx.compose.material3.Text(
                            text = priceUpdateError!!
                        )
                    }
                }
            },

            confirmButton = {

                androidx.compose.material3.TextButton(

                    onClick = {

                        val newPrice =
                            newPriceText
                                .replace(",", ".")
                                .toDoubleOrNull()

                        if (newPrice == null || newPrice <= 0) {

                            priceUpdateError =
                                "Ievadiet korektu cenu"

                        } else {

                            val editedPrice = priceToEdit

                            if (editedPrice != null) {

                                coroutineScope.launch {

                                    try {

                                        ApiClient.stationApi.updatePrice(
                                            stationFuelId = editedPrice.stationFuel.id,
                                            request = PriceRequestDto(
                                                price = newPrice,
                                                latitude = userLatitude,
                                                longitude = userLongitude,
                                                accuracyMeters = userLocationAccuracy?.toDouble()
                                            )
                                        )

                                        // Снова получаем цены из PostgreSQL
                                        val station = selectedStation

                                        if (station != null) {

                                            selectedPrices =
                                                ApiClient.stationApi
                                                    .getStationPrices(
                                                        station.id
                                                    )
                                        }

                                        priceToEdit = null
                                        priceUpdateError = null

                                    } catch (e: Exception) {

                                        Log.e(
                                            "FuelApi",
                                            "Failed to update price",
                                            e
                                        )

                                        priceUpdateError =
                                            "Neizdevās atjaunināt cenu"
                                    }
                                }
                            }
                        }
                    }
                ) {
                    androidx.compose.material3.Text(
                        "Saglabāt"
                    )
                }
            },

            dismissButton = {

                androidx.compose.material3.TextButton(

                    onClick = {
                        priceToEdit = null
                        priceUpdateError = null
                    }

                ) {
                    androidx.compose.material3.Text(
                        "Atcelt"
                    )
                }
            }
        )
    }

    ocrStation?.let { station ->
        Dialog(
            onDismissRequest = { /* Close using the explicit back button. */ },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                StationOcrScreen(
                    station = station,
                    stationFuels = stationFuels[station.id].orEmpty(),
                    onClose = {
                        ocrStation = null
                        selectedStation = station
                    },
                    onSave = save@{ rows ->
                        // Always request a NEW location before sending any price to Spring Boot.
                        if (!isLoggedIn) {
                            return@save StationOcrSaveResult(
                                errorMessage = "Lūdzu, pieslēdzieties savam kontam."
                            )
                        }
                        if (ContextCompat.checkSelfPermission(
                                context, Manifest.permission.ACCESS_FINE_LOCATION
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            return@save StationOcrSaveResult(
                                errorMessage = "Nepieciešama precīzas atrašanās vietas atļauja."
                            )
                        }

                        val location = try {
                            getFreshOcrLocation(fusedLocationClient)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }

                        if (location == null || !location.hasAccuracy() ||
                            location.accuracy > 100f ||
                            (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L > 30_000L
                        ) {
                            return@save StationOcrSaveResult(
                                errorMessage = "Neizdevās iegūt aktuālu GPS ar precizitāti līdz 100 m."
                            )
                        }

                        val distance = calculateDistanceMeters(
                            userLatitude = location.latitude,
                            userLongitude = location.longitude,
                            stationLatitude = station.latitude,
                            stationLongitude = station.longitude
                        )
                        if (distance > 300f) {
                            return@save StationOcrSaveResult(
                                errorMessage = "Cenu var saglabāt tikai līdz 300 m no DUS."
                            )
                        }

                        val saved = mutableSetOf<Long>()
                        var failure: String? = null
                        for ((fuel, price) in rows) {
                            try {
                                ApiClient.stationApi.updatePrice(
                                    stationFuelId = fuel.id,
                                    request = PriceRequestDto(
                                        price = price,
                                        latitude = location.latitude,
                                        longitude = location.longitude,
                                        accuracyMeters = location.accuracy.toDouble()
                                    )
                                )
                                saved.add(fuel.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: HttpException) {
                                failure = when (e.code()) {
                                    400 -> "Serveris noraidīja cenu vai GPS datus."
                                    401 -> "Sesija beigusies. Pieslēdzieties vēlreiz."
                                    403 -> "Serveris neatļāva cenu maiņu (GPS vai konta tiesības)."
                                    else -> "Servera kļūda: HTTP ${e.code()}."
                                }
                                break
                            } catch (e: Exception) {
                                failure = "Savienojuma kļūda: ${e.localizedMessage ?: "nezināma kļūda"}"
                                break
                            }
                        }

                        if (saved.isNotEmpty()) {
                            try {
                                val freshPrices = ApiClient.stationApi.getStationPrices(station.id)
                                selectedPrices = freshPrices
                                stationPrices = stationPrices.toMutableMap().apply {
                                    put(station.id, freshPrices)
                                }
                                selectedPriceHistory = ApiClient.stationApi.getPriceHistory(station.id)
                            } catch (e: Exception) {
                                Log.w("FuelApi", "Prices saved, but screen refresh failed", e)
                            }
                        }
                        StationOcrSaveResult(savedFuelIds = saved, errorMessage = failure)
                    }
                )
            }
        }
    }
}

private suspend fun getFreshOcrLocation(
    client: FusedLocationProviderClient
): Location? = suspendCancellableCoroutine { continuation ->
    val source = CancellationTokenSource()
    continuation.invokeOnCancellation { source.cancel() }
    try {
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, source.token)
            .addOnSuccessListener { location ->
                if (continuation.isActive) continuation.resume(location)
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
    } catch (e: Exception) {
        if (continuation.isActive) continuation.resumeWithException(e)
    }
}

@Composable
fun FuelFilterBar(
    selectedFuelCode: String?,
    otherFuelOptions: List<Pair<String, String>>,
    onFuelSelected: (String) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    extraFilters: @Composable () -> Unit = {}
) {
    var otherMenuExpanded by remember { mutableStateOf(false) }
    val otherSelected = otherFuelOptions.any { (code, _) ->
        code == selectedFuelCode
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (embedded) 0.dp else 24.dp),
        shadowElevation = if (embedded) 0.dp else 6.dp,
        color = Color.White
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = if (embedded) 0.dp else 8.dp, vertical = if (embedded) 0.dp else 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            extraFilters()
            FuelFilterChip(
                title = "95",
                code = "PETROL_95",
                selectedFuelCode = selectedFuelCode,
                onFuelSelected = onFuelSelected
            )
            FuelFilterChip(
                title = "98",
                code = "PETROL_98",
                selectedFuelCode = selectedFuelCode,
                onFuelSelected = onFuelSelected
            )
            FuelFilterChip(
                title = "Dīzelis",
                code = "DIESEL",
                selectedFuelCode = selectedFuelCode,
                onFuelSelected = onFuelSelected
            )

            Box {
                FilterChip(
                    selected = otherSelected,
                    enabled = otherFuelOptions.isNotEmpty(),
                    onClick = { otherMenuExpanded = true },
                    label = {
                        Text("Citi ▾", fontWeight = FontWeight.SemiBold)
                    }
                )

                DropdownMenu(
                    expanded = otherMenuExpanded,
                    onDismissRequest = { otherMenuExpanded = false }
                ) {
                    otherFuelOptions.forEach { (code, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(if (code == selectedFuelCode) "✓ $label" else label)
                            },
                            onClick = {
                                onFuelSelected(code)
                                otherMenuExpanded = false
                            }
                        )
                    }
                }
            }

            if (selectedFuelCode != null) {
                TextButton(
                    onClick = onClearFilter,
                    modifier = Modifier.size(40.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("✕", fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
fun FuelFilterChip(
    title: String,
    code: String,
    selectedFuelCode: String?,
    onFuelSelected: (String) -> Unit
) {

    FilterChip(
        selected = selectedFuelCode == code,

        onClick = {
            onFuelSelected(code)
        },

        label = {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold
            )
        }
    )
}

