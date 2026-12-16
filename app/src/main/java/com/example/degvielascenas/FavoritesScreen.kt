package com.example.degvielascenas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FavoritesScreen(
    isLoggedIn: Boolean,
    onLoginRequired: () -> Unit,
    favoriteStationIds: Set<Long>,
    favoritePromotionIds: Set<Long>,
    onToggleStation: (Long) -> Unit,
    onTogglePromotion: (Long) -> Unit,
    onOpenStation: (Long) -> Unit,
    onOpenPromotion: (PromotionDto) -> Unit
) {
    if (!isLoggedIn) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("♡", fontSize = 56.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Izlase", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                "Lai saglabātu iecienītās degvielas uzpildes stacijas un akcijas, " +
                    "vispirms reģistrējieties vai pieslēdzieties savam kontam.",
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onLoginRequired, modifier = Modifier.fillMaxWidth()) {
                Text("Pieslēgties / Reģistrēties")
            }
        }
        return
    }

    var tab by remember { mutableStateOf(0) }
    var stations by remember { mutableStateOf<List<StationDto>>(emptyList()) }
    var promotions by remember { mutableStateOf<List<PromotionDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        try {
            stations = ApiClient.stationApi.getStations()
            promotions = ApiClient.stationApi.getPromotions()
            loadError = null
        } catch (e: Exception) {
            loadError = "Neizdevās ielādēt saglabātos datus"
        } finally {
            loading = false
        }
    }

    val savedStations = stations.filter { it.id in favoriteStationIds }
    val savedPromotions = promotions.filter { it.id in favoritePromotionIds }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Izlase", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Saglabātās degvielas uzpildes stacijas un akcijas",
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )
        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tab == 0,
                onClick = { tab = 0 },
                label = { Text("DUS (${favoriteStationIds.size})") }
            )
            FilterChip(
                selected = tab == 1,
                onClick = { tab = 1 },
                label = { Text("Akcijas (${favoritePromotionIds.size})") }
            )
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            loadError != null -> Text(
                loadError ?: "Kļūda",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 24.dp)
            )
            tab == 0 -> {
                if (savedStations.isEmpty()) {
                    FavoritesEmpty("Nav saglabātu degvielas uzpildes staciju")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(savedStations, key = { it.id }) { station ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenStation(station.id) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(shape = CircleShape, color = Color(0xFF0C8754)) {
                                        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                station.brand?.firstOrNull()?.uppercase() ?: "D",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(station.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            station.address.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray
                                        )
                                        Text(
                                            text = "Skatīt kartē ›",
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                    }
                                    IconButton(onClick = { onToggleStation(station.id) }) {
                                        Text("♥", color = Color(0xFFE53935), fontSize = 26.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (savedPromotions.isEmpty()) {
                    FavoritesEmpty("Nav saglabātu akciju")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(savedPromotions, key = { it.id }) { promotion ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPromotion(promotion) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(promotion.brand, fontWeight = FontWeight.Bold)
                                        Text(promotion.title, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            promotion.description.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray
                                        )
                                        promotion.validUntil?.let {
                                            Text("Līdz $it", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = "Apskatīt zīmola DUS kartē ›",
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    IconButton(onClick = { onTogglePromotion(promotion.id) }) {
                                        Text("♥", color = Color(0xFFE53935), fontSize = 26.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesEmpty(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("♡", fontSize = 56.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(message, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Atveriet karti vai akciju sadaļu un piespiediet sirsniņu.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
