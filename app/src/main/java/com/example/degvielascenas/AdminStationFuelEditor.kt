package com.example.degvielascenas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.math.BigDecimal
import java.util.Locale

data class AdminStationOffer(val id: Long, val fuelTypeId: Long, val code: String,
    val typeName: String, val displayName: String, val active: Boolean, val price: Double?)
data class AdminOfferCreate(val fuelTypeId: Long, val displayName: String, val price: BigDecimal, val confirmed: Boolean)
data class AdminOfferStatus(val active: Boolean, val expectedActive: Boolean, val price: BigDecimal?, val confirmed: Boolean)

private fun offerPrice(value: String): BigDecimal? {
    val price = value.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
    return price.takeIf { it.scale() <= 3 && it >= BigDecimal("0.300") && it <= BigDecimal("5.000") }
}

@Composable
fun AdminStationFuelEditor(stationId: Long, types: List<FuelTypeDto>, enabled: Boolean, revision: Int,
    submit: (suspend () -> Unit) -> Unit) {
    val api = ApiClient.stationApi
    var offers by remember(stationId) { mutableStateOf(emptyList<AdminStationOffer>()) }
    var loading by remember(stationId) { mutableStateOf(true) }
    var loadError by remember(stationId) { mutableStateOf<String?>(null) }
    var reload by remember(stationId) { mutableStateOf(0) }
    var menu by remember(stationId) { mutableStateOf(false) }
    var selected by remember(stationId) { mutableStateOf<FuelTypeDto?>(null) }
    var name by remember(stationId) { mutableStateOf("") }
    var price by remember(stationId) { mutableStateOf("") }
    var addConfirm by remember(stationId) { mutableStateOf<AdminOfferCreate?>(null) }
    var statusConfirm by remember(stationId) { mutableStateOf<AdminStationOffer?>(null) }
    var activationPrice by remember(stationId) { mutableStateOf("") }
    val available = types.filter { type -> offers.none { it.fuelTypeId == type.id } }
    val canEdit = enabled && !loading && loadError == null
    LaunchedEffect(stationId, revision, reload) {
        loading = true; loadError = null
        try {
            offers = api.catalogStationOffers(stationId)
            selected = null; name = ""; price = ""
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            loadError = when ((e as? HttpException)?.code()) {
                401 -> "Sesija nav derīga. Pieslēdzieties vēlreiz."
                403 -> "Jums nav tiesību veikt šo darbību."
                else -> "Neizdevās ielādēt degvielas piedāvājumus."
            }
        } finally { loading = false }
    }
    HorizontalDivider()
    Text("Pieejamie degvielas veidi", style = MaterialTheme.typography.titleMedium)
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    loadError?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { reload++ }, enabled = enabled) { Text("Mēģināt vēlreiz") }
    }
    if (!loading && loadError == null) {
        val activeCount = offers.count { it.active }
        offers.forEach { offer ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(offer.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(offer.code + " · " + if (offer.active) "Aktīvs" else "Neaktīvs", style = MaterialTheme.typography.bodySmall)
                    offer.price?.let { Text((if (offer.active) "Cena: " else "Iepriekšējā cena: ") + String.format(Locale.US, "%.3f €/l", it)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = canEdit && (!offer.active || activeCount > 1), onClick = {
                            activationPrice = ""; statusConfirm = offer
                        }) { Text(if (offer.active) "Deaktivizēt" else "Aktivizēt") }
                    }
                }
            }
        }
        if (activeCount == 1) Text("DUS jāpaliek vismaz vienam degvielas veidam.", style = MaterialTheme.typography.bodySmall)
        if (available.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { menu = true }, enabled = canEdit, modifier = Modifier.fillMaxWidth()) {
                    Text(selected?.name ?: "+ Pievienot degvielas veidu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    available.forEach { type -> DropdownMenuItem(text = { Text(type.name + " (" + type.code + ")") }, onClick = {
                        selected = type; name = type.name; price = ""; menu = false
                    }) }
                }
            }
            selected?.let { type ->
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Degvielas nosaukums") },
                    enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Sākotnējā cena (EUR/l)") },
                    enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = price.isNotBlank() && offerPrice(price) == null)
                Button(enabled = canEdit && name.isNotBlank() && name.trim().length <= 255 && offerPrice(price) != null,
                    modifier = Modifier.fillMaxWidth(), onClick = {
                        offerPrice(price)?.let { p -> addConfirm = AdminOfferCreate(type.id, name.trim(), p, true) }
                    }) { Text("Pievienot") }
            }
        }
    }
    addConfirm?.let { request ->
        AlertDialog(onDismissRequest = { addConfirm = null }, title = { Text("Pievienot degvielas veidu?") },
            text = { Text("${request.displayName}: ${request.price.toPlainString()} EUR/l") },
            confirmButton = { TextButton(enabled = canEdit, onClick = {
                addConfirm = null; submit { api.catalogAddOffer(stationId, request) }
            }) { Text("Apstiprināt") } },
            dismissButton = { TextButton(onClick = { addConfirm = null }) { Text("Atcelt") } })
    }
    statusConfirm?.let { offer ->
        AlertDialog(onDismissRequest = { statusConfirm = null },
            title = { Text(if (offer.active) "Deaktivizēt degvielas veidu?" else "Aktivizēt degvielas veidu?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(offer.displayName)
                    Text(if (offer.active) "Cenu vēsture tiks saglabāta." else "Norādiet pašreizējo cenu. Iepriekšējā cenu vēsture tiks saglabāta.")
                    if (!offer.active) OutlinedTextField(value = activationPrice, onValueChange = { activationPrice = it },
                        label = { Text("Cena (EUR/l)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = activationPrice.isNotBlank() && offerPrice(activationPrice) == null)
                }
            },
            confirmButton = { TextButton(enabled = canEdit && (offer.active || offerPrice(activationPrice) != null), onClick = {
                val request = AdminOfferStatus(!offer.active, offer.active, if (offer.active) null else offerPrice(activationPrice), true)
                statusConfirm = null; submit { api.catalogSetOfferActive(stationId, offer.id, request) }
            }) { Text("Apstiprināt") } },
            dismissButton = { TextButton(onClick = { statusConfirm = null }) { Text("Atcelt") } })
    }
}
