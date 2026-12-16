package com.example.degvielascenas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ProfilePriceHistoryPage(
    val items: List<ProfilePriceHistoryItem>, val total: Long,
    val hasNext: Boolean, val admin: Boolean
)

data class ProfilePriceHistoryItem(
    val id: Long, val stationId: Long, val stationName: String, val brand: String?,
    val address: String?, val fuelCode: String, val fuelName: String,
    val previousPrice: Double?, val price: Double, val recordedAt: String,
    val username: String?, val mine: Boolean
)

@Composable
fun ProfileHistoryEntry(user: AuthUserDto, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Text("↺", Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Cenu izmaiņu vēsture", fontWeight = FontWeight.Bold)
                Text(if (user.role == "ADMIN") "Lietotāju cenu atjauninājumi" else "Mani cenu atjauninājumi",
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
fun ProfilePriceHistoryScreen(user: AuthUserDto, onBack: () -> Unit, targetUser: AdminUserItem? = null) {
    BackHandler(onBack = onBack)
    var mine by rememberSaveable(user.id) { mutableStateOf(false) }
    var fuel by rememberSaveable(user.id) { mutableStateOf("") }
    var page by rememberSaveable(user.id) { mutableStateOf(0) }
    var revision by remember { mutableStateOf(0) }
    var response by remember(user.id, mine, fuel, page, revision) { mutableStateOf<ProfilePriceHistoryPage?>(null) }
    var error by remember(user.id, mine, fuel, page, revision) { mutableStateOf<String?>(null) }
    var isAdmin by remember(user.id) { mutableStateOf(user.role == "ADMIN") }
    var menuOpen by remember { mutableStateOf(false) }
    val fuels = listOf("" to "Visi degvielas veidi", "PETROL_95" to "95 benzīns",
        "PETROL_98" to "98 benzīns", "DIESEL" to "Dīzeļdegviela", "LPG" to "LPG")
    LaunchedEffect(user.id, mine, fuel, page, revision) {
        try {
            val result = ApiClient.stationApi.getProfilePriceHistory(mine, fuel, page, targetUser?.id)
            isAdmin = result.admin
            response = result
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            error = when (e.code()) {
                401 -> "Sesija beigusies. Pieslēdzieties atkārtoti."
                403 -> "Jums nav piekļuves šai informācijai."
                else -> "Neizdevās ielādēt vēsturi (${e.code()})."
            }
        } catch (e: Exception) {
            error = "Neizdevās savienoties ar serveri."
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(if (targetUser == null) "← Profils" else "← Lietotājs") }
                TextButton(onClick = { page = 0; revision++ }) { Text("Atjaunot") }
            }
            Text("Cenu izmaiņu vēsture", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            Text(targetUser?.username ?: if (isAdmin) "Lietotāju aktivitāte" else "Tavi degvielas cenu atjauninājumi",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (targetUser != null) "Lietotāja atjauninājumi" else if (isAdmin && !mine) "Kopā reģistrētie atjauninājumi" else "Mani atjauninājumi",
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(response?.total?.toString() ?: "—", style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Izvēlētajā filtrā", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        if (isAdmin && targetUser == null) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !mine, onClick = { mine = false; page = 0 }, label = { Text("Visi lietotāji") })
                FilterChip(selected = mine, onClick = { mine = true; page = 0 }, label = { Text("Mani ieraksti") })
            }
        }
        item {
            Box {
                OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(fuels.firstOrNull { it.first == fuel }?.second ?: fuel)
                    Spacer(Modifier.weight(1f)); Text("⌄")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    fuels.forEach { (code, name) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { fuel = code; page = 0; menuOpen = false })
                    }
                }
            }
        }
        val data = response
        if (error != null) item {
            Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { revision++ }) { Text("Mēģināt vēlreiz") }
        } else if (data == null) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (data.items.isEmpty()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nav cenu atjauninājumu", fontWeight = FontWeight.Bold)
                    Text("Šeit parādīsies apstiprinātie cenu atjauninājumi.")
                }
            }
        } else {
            val groups = data.items.groupBy { it.stationId to it.recordedAt.take(10) }.values.toList()
            items(groups, key = { "${it.first().stationId}:${it.first().recordedAt.take(10)}" }) { group -> HistoryStationCard(group) }
        }
        if (data != null && (page > 0 || data.hasNext)) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { page-- }, enabled = page > 0) { Text("Iepriekšējā") }
                Text("${page + 1}. lapa")
                OutlinedButton(onClick = { page++ }, enabled = data.hasNext) { Text("Nākamā") }
            }
        }
    }
}

@Composable
private fun HistoryStationCard(group: List<ProfilePriceHistoryItem>) {
    val first = group.first()
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Text((first.brand ?: first.stationName).take(1).uppercase(Locale.ROOT), fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(first.stationName, fontWeight = FontWeight.Bold)
                    Text(first.address.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(historyDate(first.recordedAt).substringBefore(" • "), fontWeight = FontWeight.SemiBold)
                Text("${group.size} atjauninājumi", style = MaterialTheme.typography.bodySmall)
            }
            group.forEach { item ->
                HorizontalDivider()
                val diff = item.previousPrice?.let { item.price - it }
                val changeColor = when {
                    diff == null || kotlin.math.abs(diff) < 0.0005 -> MaterialTheme.colorScheme.onSurfaceVariant
                    diff < 0 -> Color(0xFF167347)
                    else -> MaterialTheme.colorScheme.error
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.fuelName, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text(historyMoney(item.price), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    if (item.previousPrice != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(historyMoney(item.previousPrice), textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.bodySmall)
                            Text("Izmaiņa:", style = MaterialTheme.typography.bodySmall)
                            Text(String.format(Locale.ROOT, "%+.3f €", if (kotlin.math.abs(diff ?: 0.0) < 0.0005) 0.0 else diff), color = changeColor, style = MaterialTheme.typography.bodySmall)
                        }
                    } else Text("Iepriekšējā cena nav zināma", style = MaterialTheme.typography.bodySmall)
                    Text("${historyDate(item.recordedAt).substringAfter(" • ")} · ${item.username ?: "Nav zināms"}${if (item.mine) " (es)" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun historyMoney(price: Double) = String.format(Locale.ROOT, "%.3f €", price)
private fun historyDate(value: String): String = try {
    LocalDateTime.parse(value).format(DateTimeFormatter.ofPattern("dd.MM.yyyy • HH:mm:ss"))
} catch (_: Exception) { value }
