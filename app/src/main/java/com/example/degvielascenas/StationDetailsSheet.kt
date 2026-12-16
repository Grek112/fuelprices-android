package com.example.degvielascenas

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationDetailsSheet(
    station: StationDto,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    prices: List<CurrentPriceDto>,
    priceHistory: List<PriceHistoryDto>,
    historyLoading: Boolean,
    historyError: String?,
    pricesLoading: Boolean,
    pricesError: String?,
    distanceMeters: Float?,
    locationMessage: String?,
    onDismiss: () -> Unit,
    onUpdatePrice: (CurrentPriceDto) -> Unit,
    onOpenOcr: () -> Unit,
    onRouteClick: () -> Unit
) {

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFDFBFF),
        shape = RoundedCornerShape(
            topStart = 28.dp,
            topEnd = 28.dp
        )
    ) {

        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 32.dp
                )
        ) {

            // -------------------------------------------------
            // HEADER
            // -------------------------------------------------

            val stationImage = getStationImage(station.brand)

            if (stationImage != null) {
                Image(
                    painter = painterResource(id = stationImage),
                    contentDescription = station.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentScale = ContentScale.Crop
                )

                Spacer(
                    modifier = Modifier.height(16.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {

                Surface(
                    modifier = Modifier.size(58.dp),
                    shape = CircleShape,
                    color = brandColor(station.brand)
                ) {

                    Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = brandLetter(station.brand),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.width(14.dp)
                )

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = station.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )

                    station.address?.let {

                        Spacer(
                            modifier = Modifier.height(3.dp)
                        )

                        Text(
                            text = it,
                            color = Color.Gray,
                            fontSize = 14.sp
                        )
                    }
                }

                distanceMeters?.let {

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFF1F3F4)
                    ) {

                        Text(
                            text =
                                if (it < 1000) {
                                    "${it.toInt()} m"
                                } else {
                                    String.format(
                                        Locale.US,
                                        "%.1f km",
                                        it / 1000f
                                    )
                                },
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 8.dp
                            ),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Text(
                        text = if (isFavorite) "♥" else "♡",
                        color = if (isFavorite) Color(0xFFE53935) else Color(0xFF666666),
                        fontSize = 28.sp
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(22.dp)
            )

            HorizontalDivider()

            Spacer(
                modifier = Modifier.height(18.dp)
            )

            // -------------------------------------------------
            // CURRENT PRICES TITLE
            // -------------------------------------------------

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "Pašreizējās cenas",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                latestUpdate(prices)?.let {

                    Text(
                        text = "Atjaunināts $it",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(14.dp)
            )

            // -------------------------------------------------
            // FUEL PRICES
            // -------------------------------------------------

            when {

                pricesLoading -> {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        contentAlignment = Alignment.Center
                    ) {

                        CircularProgressIndicator()
                    }
                }

                pricesError != null -> {

                    Text(
                        text = "Neizdevās ielādēt cenas.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                prices.isEmpty() -> {

                    Text(
                        text = "Cenas nav pieejamas.",
                        color = Color.Gray
                    )
                }

                else -> {

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(
                                rememberScrollState()
                            ),
                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {

                        prices.forEach { price ->

                            FuelPriceCard(
                                price = price,
                                onUpdate = {
                                    onUpdatePrice(price)
                                }
                            )
                        }
                    }
                }
            }

            if (locationMessage != null) {

                Spacer(
                    modifier = Modifier.height(12.dp)
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF3E0)
                ) {

                    Text(
                        text = locationMessage,
                        modifier = Modifier.padding(12.dp),
                        color = Color(0xFF8A4B00),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(20.dp)
            )

            // -------------------------------------------------
            // ACTIONS
            // -------------------------------------------------

            Button(
                onClick = onOpenOcr,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "📷 Nofotografēt cenu stendu",
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Cenas var mainīt arī manuāli, spiežot Atjaunināt pie degvielas veida.",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onRouteClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {

                Text(
                    text = "Sākt maršrutu",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(
                modifier = Modifier.height(22.dp)
            )

            HorizontalDivider()

            Spacer(
                modifier = Modifier.height(20.dp)
            )

            // -------------------------------------------------
            // STATISTICS
            // -------------------------------------------------

            Text(
                text = "Informācija",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(10.dp)
            ) {

                StatisticCard(
                    title = "Degvielas veidi",
                    value = prices.size.toString(),
                    modifier = Modifier.weight(1f)
                )

                StatisticCard(
                    title = "Attālums",
                    value =
                        distanceMeters?.let {
                            if (it < 1000) {
                                "${it.toInt()} m"
                            } else {
                                String.format(
                                    Locale.US,
                                    "%.1f km",
                                    it / 1000f
                                )
                            }
                        } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(
                modifier = Modifier.height(24.dp)
            )

            // -------------------------------------------------
            // PRICE HISTORY
            // -------------------------------------------------

            Text(
                text = "Cenu vēsture",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            when {

                historyLoading -> {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                historyError != null -> {

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFF5F5F5)
                    ) {

                        Text(
                            text = historyError,
                            modifier = Modifier.padding(20.dp),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                priceHistory.isEmpty() -> {

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(125.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFF5F5F5)
                    ) {

                        Box(
                            contentAlignment = Alignment.Center
                        ) {

                            Text(
                                text = "Cenu vēsture vēl nav pieejama",
                                color = Color.Gray
                            )
                        }
                    }
                }

                else -> {

                    PriceHistoryChart(
                        history = priceHistory
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(20.dp)
            )
        }
    }
}

@Composable
private fun FuelPriceCard(
    price: CurrentPriceDto,
    onUpdate: () -> Unit
) {

    val fuelCode =
        price.stationFuel.fuelType.code

    Card(
        modifier = Modifier.width(145.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {

        Column(
            modifier = Modifier.padding(14.dp)
        ) {

            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = fuelColor(fuelCode)
            ) {

                Box(
                    contentAlignment = Alignment.Center
                ) {

                    Text(
                        text = fuelShortName(fuelCode),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(10.dp)
            )

            Text(
                text = fuelDisplayName(fuelCode),
                fontWeight = FontWeight.SemiBold
            )

            Spacer(
                modifier = Modifier.height(6.dp)
            )

            Text(
                text = String.format(
                    Locale.US,
                    "%.3f €",
                    price.price
                ),
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF087F3D)
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Text(
                text = formatUpdateTime(price.updatedAt),
                fontSize = 11.sp,
                color = Color.Gray
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            TextButton(
                onClick = onUpdate,
                contentPadding = PaddingValues(0.dp)
            ) {

                Text(
                    text = "Atjaunināt"
                )
            }
        }
    }
}

@Composable
private fun StatisticCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF4F6F5)
    ) {

        Column(
            modifier = Modifier.padding(14.dp)
        ) {

            Text(
                text = title,
                fontSize = 12.sp,
                color = Color.Gray
            )

            Spacer(
                modifier = Modifier.height(5.dp)
            )

            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun fuelShortName(
    code: String
): String {

    return when (code) {

        "PETROL_95" -> "95"
        "PETROL_98" -> "98"
        "DIESEL" -> "D"
        "LPG" -> "LPG"

        else -> "?"
    }
}

private fun fuelDisplayName(
    code: String
): String {

    return when (code) {

        "PETROL_95" -> "95 benzīns"
        "PETROL_98" -> "98 benzīns"
        "DIESEL" -> "Dīzelis"
        "LPG" -> "LPG"

        else -> code
    }
}

private fun fuelColor(
    code: String
): Color {

    return when (code) {

        "PETROL_95" ->
            Color(0xFF149447)

        "PETROL_98" ->
            Color(0xFF555555)

        "DIESEL" ->
            Color(0xFF444444)

        "LPG" ->
            Color(0xFF7B4BB7)

        else ->
            Color(0xFF777777)
    }
}

private fun brandColor(
    brand: String?
): Color {

    return when (
        brand
            ?.lowercase()
            ?.trim()
    ) {

        "circle k" ->
            Color(0xFFD71920)

        "neste" ->
            Color(0xFF0054A6)

        "virši",
        "virsi" ->
            Color(0xFF009B4D)

        "viada" ->
            Color(0xFFE53935)

        else ->
            Color(0xFF158447)
    }
}

private fun brandLetter(
    brand: String?
): String {

    return when (
        brand
            ?.lowercase()
            ?.trim()
    ) {

        "circle k" -> "K"
        "neste" -> "N"

        "virši",
        "virsi" -> "V"

        "viada" -> "V"

        else ->
            brand
                ?.firstOrNull()
                ?.uppercase()
                ?: "D"
    }
}

private fun formatUpdateTime(
    value: String
): String {

    return try {

        val date =
            LocalDateTime.parse(value)

        date.format(
            DateTimeFormatter.ofPattern(
                "dd.MM HH:mm"
            )
        )

    } catch (e: Exception) {

        value
    }
}

private fun latestUpdate(
    prices: List<CurrentPriceDto>
): String? {

    val latest =
        prices
            .mapNotNull {
                try {
                    LocalDateTime.parse(
                        it.updatedAt
                    )
                } catch (e: Exception) {
                    null
                }
            }
            .maxOrNull()
            ?: return null

    return latest.format(
        DateTimeFormatter.ofPattern(
            "dd.MM HH:mm"
        )
    )
}

private fun getStationImage(brand: String?): Int? {
    val normalizedBrand = brand?.lowercase() ?: return null

    return when {
        "circle k" in normalizedBrand ->
            R.drawable.station_circle_k

        "neste" in normalizedBrand ->
            R.drawable.station_neste

        "vir" in normalizedBrand ->
            R.drawable.station_virsi

        "viada" in normalizedBrand ->
            R.drawable.station_viada

        "kool" in normalizedBrand ->
            R.drawable.station_kool

        "strauj" in normalizedBrand ->
            R.drawable.station_straujupite

        else -> null
    }
}

@Composable
private fun PriceHistoryChart(
    history: List<PriceHistoryDto>
) {

    val sortedHistory =
        history.sortedBy { it.recordedAt }

    if (sortedHistory.isEmpty()) {
        return
    }

    val prices = sortedHistory.map { it.price }

    val minPrice = prices.minOrNull() ?: return
    val maxPrice = prices.maxOrNull() ?: return

    val range =
        if (maxPrice - minPrice < 0.001) {
            0.01
        } else {
            maxPrice - minPrice
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF5F7F5)
    ) {

        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.SpaceBetween
            ) {

                Text(
                    text = "Pēdējās 7 dienas",
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = String.format(
                        Locale.US,
                        "%.3f €",
                        sortedHistory.last().price
                    ),
                    color = Color(0xFF087F3D),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(
                modifier = Modifier.height(16.dp)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {

                val leftPadding = 10.dp.toPx()
                val rightPadding = 10.dp.toPx()
                val topPadding = 10.dp.toPx()
                val bottomPadding = 10.dp.toPx()

                val chartWidth =
                    size.width -
                            leftPadding -
                            rightPadding

                val chartHeight =
                    size.height -
                            topPadding -
                            bottomPadding

                // horizontal grid lines
                for (i in 0..4) {

                    val y =
                        topPadding +
                                chartHeight * i / 4f

                    drawLine(
                        color = Color(0xFFDADADA),
                        start = Offset(
                            leftPadding,
                            y
                        ),
                        end = Offset(
                            size.width - rightPadding,
                            y
                        ),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val points =
                    sortedHistory.mapIndexed { index, item ->

                        val x =
                            if (sortedHistory.size == 1) {
                                size.width / 2f
                            } else {
                                leftPadding +
                                        chartWidth *
                                        index /
                                        (sortedHistory.size - 1).toFloat()
                            }

                        val normalized =
                            ((item.price - minPrice) / range)
                                .toFloat()

                        val y =
                            topPadding +
                                    chartHeight *
                                    (1f - normalized)

                        Offset(
                            x = x,
                            y = y
                        )
                    }

                if (points.size >= 2) {

                    val path = Path()

                    path.moveTo(
                        points.first().x,
                        points.first().y
                    )

                    points.drop(1).forEach { point ->

                        path.lineTo(
                            point.x,
                            point.y
                        )
                    }

                    drawPath(
                        path = path,
                        color = Color(0xFF149447),
                        style = Stroke(
                            width = 3.dp.toPx()
                        )
                    )
                }

                points.forEach { point ->

                    drawCircle(
                        color = Color(0xFF149447),
                        radius = 5.dp.toPx(),
                        center = point
                    )

                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = point
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.SpaceBetween
            ) {

                sortedHistory.forEach { item ->

                    val date =
                        try {
                            LocalDateTime
                                .parse(item.recordedAt)
                                .format(
                                    DateTimeFormatter.ofPattern(
                                        "dd.MM"
                                    )
                                )
                        } catch (e: Exception) {
                            ""
                        }

                    Text(
                        text = date,
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}
