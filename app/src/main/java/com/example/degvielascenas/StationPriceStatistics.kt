package com.example.degvielascenas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface HistoryState {
    data object Loading : HistoryState
    data class Ready(val statistics: PriceStatistics?) : HistoryState
    data class Error(val message: String) : HistoryState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationPriceStatistics(
    stationId: Long,
    availableFuels: List<StationFuelDto>,
    currentPrices: List<CurrentPriceDto>
) {
    val fuels = (availableFuels + currentPrices.map { it.stationFuel })
        .filter { it.station.id == stationId }
        .distinctBy { it.id }
        .sortedWith(compareBy<StationFuelDto> {
            when (it.fuelType.code) { "PETROL_95" -> 0; "PETROL_98" -> 1; "DIESEL" -> 2; else -> 3 }
        }.thenBy { it.displayName })
    var selectedId by remember(stationId) { mutableStateOf<Long?>(null) }
    var days by remember(stationId) { mutableStateOf(7) }
    var retry by remember(stationId) { mutableStateOf(0) }
    val selected = fuels.firstOrNull { it.id == selectedId } ?: fuels.firstOrNull()
    val revision = currentPrices.filter { it.stationFuel.station.id == stationId }
        .map { Triple(it.id, it.updatedAt, it.price) }

    Text("Cenu vēsture un statistika", fontSize = 19.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    if (selected == null) {
        Text("Izvēlētajiem kritērijiem nav pieejamu cenu vēstures datu.", color = Color.Gray)
        Text("Nav pieejamu datu statistikas aprēķināšanai.", color = Color.Gray)
        return
    }
    val fuelId = selected.id
    var state by remember(stationId, fuelId, days, retry, revision) { mutableStateOf<HistoryState>(HistoryState.Loading) }
    LaunchedEffect(stationId, fuelId, days, retry, revision) {
        try {
            val history = ApiClient.stationApi.getPriceHistory(stationId, days, fuelId)
            state = HistoryState.Ready(calculatePriceStatistics(history, stationId, fuelId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            state = HistoryState.Error("Neizdevās izveidot savienojumu ar serveri. Pārbaudiet interneta savienojumu.")
        } catch (e: Exception) {
            state = HistoryState.Error("Radās servera kļūda. Mēģiniet vēlreiz vēlāk.")
        }
    }

    Text("Degvielas veids", fontSize = 12.sp, color = Color.Gray)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        fuels.forEach { fuel ->
            FilterChip(selected = fuel.id == fuelId, onClick = { selectedId = fuel.id }, label = { Text(fuel.displayName) })
        }
    }
    Text("Laika periods", fontSize = 12.sp, color = Color.Gray)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(7, 30, 90).forEach { period ->
            FilterChip(selected = period == days, onClick = { days = period }, label = { Text("$period dienas", fontSize = 12.sp) })
        }
    }
    Spacer(Modifier.height(8.dp))
    when (val result = state) {
        HistoryState.Loading -> Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is HistoryState.Error -> {
            Text(result.message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { retry++ }) { Text("Mēģināt vēlreiz") }
        }
        is HistoryState.Ready -> {
            val statistics = result.statistics
            if (statistics == null) {
                Text("Izvēlētajiem kritērijiem nav pieejamu cenu vēstures datu.", color = Color.Gray)
                Spacer(Modifier.height(6.dp))
                Text("Nav pieejamu datu statistikas aprēķināšanai.", color = Color.Gray)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatisticsValue("Minimālā", statistics.minimum, Modifier.weight(1f))
                    StatisticsValue("Vidējā", statistics.average, Modifier.weight(1f))
                    StatisticsValue("Maksimālā", statistics.maximum, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                StatisticsChart(statistics)
            }
        }
    }
}

private fun priceLabel(price: Double) = String.format(Locale.US, "%.3f", price)

@Composable
private fun StatisticsValue(label: String, value: Double, modifier: Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(14.dp), color = Color(0xFFF4F6F5)) {
        Column(Modifier.padding(9.dp)) {
            Text(label, fontSize = 11.sp, color = Color.Gray)
            Text(priceLabel(value), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF087F3D))
            Text("€/l", fontSize = 11.sp, color = Color.Gray)
        }
    }
}

@Composable
private fun StatisticsChart(statistics: PriceStatistics) {
    val points = statistics.points
    val low = if (statistics.maximum - statistics.minimum < 0.004) statistics.minimum - 0.005 else statistics.minimum
    val high = if (statistics.maximum - statistics.minimum < 0.004) statistics.maximum + 0.005 else statistics.maximum
    val first = points.first().time
    val last = points.last().time
    val span = Duration.between(first, last).toMillis()
    val format = DateTimeFormatter.ofPattern(if (first.toLocalDate() == last.toLocalDate()) "HH:mm:ss" else "dd.MM.yy")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color(0xFFF5F7F5)) {
        Column(Modifier.padding(12.dp)) {
            Text("Cena (EUR/l)", fontSize = 12.sp, color = Color.Gray)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.width(49.dp).height(174.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    repeat(5) { tick -> Text(priceLabel(high - (high - low) * tick / 4.0), fontSize = 10.sp, color = Color.Gray) }
                }
                Column(Modifier.weight(1f)) {
                    Canvas(Modifier.fillMaxWidth().height(174.dp)) {
                        val pad = 7.dp.toPx()
                        val w = (size.width - 2 * pad).coerceAtLeast(1f)
                        val h = (size.height - 2 * pad).coerceAtLeast(1f)
                        repeat(5) { tick ->
                            val y = pad + h * tick / 4f
                            drawLine(Color(0xFFD8DFDA), Offset(pad, y), Offset(pad + w, y), strokeWidth = 1.dp.toPx())
                        }
                        val coordinates = points.map { point ->
                            Offset(pad + w * statistics.xFraction(point).toFloat(),
                                pad + h * (1.0 - (point.price - low) / (high - low)).toFloat())
                        }
                        if (coordinates.size > 1) {
                            val path = Path().apply {
                                moveTo(coordinates.first().x, coordinates.first().y)
                                coordinates.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, Color(0xFF149447), style = Stroke(width = 2.dp.toPx()))
                        }
                        coordinates.forEach { drawCircle(Color(0xFF149447), radius = 3.dp.toPx(), center = it) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (span <= 0) Arrangement.Center else Arrangement.SpaceBetween) {
                        Text(first.format(format), fontSize = 10.sp, color = Color.Gray)
                        if (span > 0) {
                            Text(first.plusNanos(span / 2 * 1_000_000L).format(format), fontSize = 10.sp, color = Color.Gray)
                            Text(last.format(format), fontSize = 10.sp, color = Color.Gray)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (first.toLocalDate() == last.toLocalDate()) {
                Text(first.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")), fontSize = 11.sp, color = Color.Gray)
            }
            Text("Ieraksti: ${points.size}", fontSize = 12.sp, color = Color.Gray)
            if (points.size == 1) Text("Pieejams viens cenas ieraksts.", fontSize = 12.sp, color = Color.Gray)
        }
    }
}
