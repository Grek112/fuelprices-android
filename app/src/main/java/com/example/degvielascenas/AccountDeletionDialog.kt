package com.example.degvielascenas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class AdminDeleteRequest(val confirmed: Boolean)

@Composable
fun AccountDeletionDialog(username: String, targetId: Long?, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val self = targetId == null
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (self) "Dzēst savu kontu?" else "Dzēst lietotāja kontu?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(username, style = MaterialTheme.typography.titleMedium)
                Text("Pēc konta dzēšanas vairs nebūs iespējams pieslēgties. Iepriekšējo cenu izmaiņu vēsture un tās autorība tiks saglabāta.")
                Text("Pēdējo sistēmas pārvaldnieka kontu dzēst nevar.", style = MaterialTheme.typography.bodySmall)
                if (self) {
                    OutlinedTextField(password, { password = it; error = null },
                        label = { Text("Pašreizējā parole") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (!self || (password.isNotEmpty() && password.toByteArray(Charsets.UTF_8).size <= 72)),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        try {
                            if (targetId == null) ApiClient.authApi.deleteSelf(SelfDeleteRequest(password, true))
                            else ApiClient.stationApi.adminDeleteAccount(targetId, AdminDeleteRequest(true))
                            password = ""
                            onDeleted()
                        } catch (e: CancellationException) { throw e }
                        catch (e: HttpException) {
                            error = when (e.code()) {
                                400 -> "Pārbaudiet ievadītos datus."
                                401 -> "Sesija beigusies. Pieslēdzieties atkārtoti."
                                403 -> if (self) "Nepareiza pašreizējā parole vai nav piekļuves." else "Darbība nav atļauta."
                                404 -> "Lietotāja konts nav atrasts vai jau ir dzēsts."
                                409 -> "Kontu nevar dzēst. Sistēmā jāpaliek vismaz vienam aktīvam pārvaldniekam."
                                else -> "Servera kļūda (${e.code()})."
                            }
                        } catch (e: Exception) { error = "Neizdevās savienoties ar serveri." }
                        finally { busy = false }
                    }
                }) { Text(if (busy) "Dzēš..." else "Dzēst kontu") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Atcelt") } }
    )
}
