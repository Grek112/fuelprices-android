package com.example.degvielascenas

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun PromotionsScreen(
    favoritePromotionIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    onOpenPromotion: (PromotionDto) -> Unit = {}
) {

    var promotions by remember {
        mutableStateOf<List<PromotionDto>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf("VISAS") }

    LaunchedEffect(Unit) {
        try {
            promotions = ApiClient.stationApi.getPromotions()
        } catch (e: Exception) {
            error = "Neizdevās ielādēt akcijas."
        } finally {
            loading = false
        }
    }

    val filtered = promotions.filter {
        category == "VISAS" || it.category == category
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F9FA))
    ) {

        Text(
            text = "Akcijas",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                start = 16.dp,
                top = 20.dp
            )
        )

        Text(
            text = "Īpašie piedāvājumi degvielas uzpildes stacijās",
            modifier = Modifier.padding(
                start = 16.dp,
                top = 4.dp,
                bottom = 12.dp
            )
        )

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                "Visas" to "VISAS",
                "Degviela" to "DEGVIELA",
                "Veikals" to "VEIKALS",
                "Automazgātava" to "AUTOMAZGATAVA"
            )

            filters.forEach { (label, value) ->
                FilterChip(
                    selected = category == value,
                    onClick = { category = value },
                    label = { Text(label) }
                )
            }
        }

        when {
            loading -> CircularProgressIndicator(
                modifier = Modifier.padding(24.dp)
            )

            error != null -> Text(
                text = error!!,
                modifier = Modifier.padding(16.dp)
            )

            filtered.isEmpty() -> Text(
                text = "Šajā kategorijā akciju nav.",
                modifier = Modifier.padding(16.dp)
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { promotion ->
                    PromotionCard(
                        promotion = promotion,
                        isFavorite = promotion.id in favoritePromotionIds,
                        onToggleFavorite = { onToggleFavorite(promotion.id) },
                        onOpenPromotion = { onOpenPromotion(promotion) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PromotionCard(
    promotion: PromotionDto,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenPromotion: () -> Unit
) {

    val imageRes = when {
        promotion.brand.contains("circle k", true) ->
            R.drawable.station_circle_k

        promotion.brand.contains("neste", true) ->
            R.drawable.station_neste

        promotion.brand.contains("vir", true) ->
            R.drawable.station_virsi

        promotion.brand.contains("viada", true) ->
            R.drawable.station_viada

        promotion.brand.contains("kool", true) ->
            R.drawable.station_kool

        promotion.brand.contains("strauj", true) ->
            R.drawable.station_straujupite

        else -> null
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPromotion),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Column(modifier = Modifier.weight(1f)) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = promotion.brand,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleFavorite) {
                        Text(
                            text = if (isFavorite) "♥" else "♡",
                            color = if (isFavorite) Color(0xFFE53935) else Color.Gray,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = promotion.title,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = promotion.description.orEmpty(),
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = promotion.category,
                    color = Color(0xFF00864A),
                    style = MaterialTheme.typography.labelMedium
                )

                Text(
                    text = "Apskatīt DUS kartē ›",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall
                )

                promotion.validUntil?.let {
                    Text(
                        text = "Līdz $it",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (imageRes != null) {
                Image(
                    painter = painterResource(imageRes),
                    contentDescription = promotion.brand,
                    modifier = Modifier
                        .width(112.dp)
                        .height(130.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}
