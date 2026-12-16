package com.example.degvielascenas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun normalizeFuelBrand(value: String?): String =
    value.orEmpty()
        .trim()
        .lowercase(Locale.ROOT)
        .replace('š', 's')
        .replace('ī', 'i')
        .replace('ā', 'a')
        .replace('ū', 'u')
        .replace('ž', 'z')

/**
 * Promotions currently have a brand, but no station_id.
 * Let users choose a station of that brand instead of guessing.
 */
@Composable
fun PromotionStationPicker(
    promotion: PromotionDto?,
    onDismiss: () -> Unit,
    onOpenStation: (Long) -> Unit
) {
    if (promotion == null) return

    var stations by remember(promotion.id) {
        mutableStateOf<List<StationDto>>(emptyList())
    }
    var loading by remember(promotion.id) { mutableStateOf(true) }
    var error by remember(promotion.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(promotion.id) {
        loading = true
        error = null
        try {
            stations = ApiClient.stationApi.getStations()
        } catch (e: Exception) {
            error = "Neizdevās ielādēt DUS"
        } finally {
            loading = false
        }
    }

    val brand = normalizeFuelBrand(promotion.brand)
    val matches = stations
        .filter { normalizeFuelBrand(it.brand) == brand }
        .sortedBy { it.name }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Izvēlies DUS kartē") },
        text = {
            Column {
                Text(
                    text = "${promotion.brand}: ${promotion.title}",
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Akcija nav piesaistīta konkrētai DUS datubāzē. " +
                        "Izvēlies ${promotion.brand} staciju kartē. " +
                        "Pārbaudi akcijas nosacījumus pirms apmeklējuma.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))

                when {
                    loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    error != null -> Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error
                    )
                    matches.isEmpty() -> Text(
                        text = "Šī zīmola DUS mūsu kartē nav atrastas."
                    )
                    else -> LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(matches, key = { it.id }) { station ->
                            TextButton(
                                onClick = { onOpenStation(station.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(station.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        station.address.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Aizvērt") }
        }
    )
}
