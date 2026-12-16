package com.example.degvielascenas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
fun SelfProfileOverview(user: AuthUserDto) {
    var info by remember(user.id) { mutableStateOf<SelfProfileSummary?>(null) }
    var failed by remember(user.id) { mutableStateOf(false) }
    var refresh by remember(user.id) { mutableStateOf(0) }
    LaunchedEffect(user.id, refresh) {
        failed = false
        try { info = ApiClient.authApi.profileSummary() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text((info?.username ?: user.username).take(1).uppercase(), style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Text(info?.username ?: user.username, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(info?.email ?: user.email, style = MaterialTheme.typography.bodyMedium)
            Text(if (user.role == "ADMIN") "Administrators" else "Reģistrēts lietotājs", style = MaterialTheme.typography.bodySmall)
            info?.let { Text("Reģistrēts: " + it.createdAt.take(10).split("-").reversed().joinToString("."), style = MaterialTheme.typography.bodySmall) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileStat("Cenu atjauninājumi", info?.priceUpdates, Modifier.weight(1f))
        ProfileStat("Izlases objekti", info?.let { it.favoriteStations + it.favoritePromotions }, Modifier.weight(1f))
    }
    if (failed) {
        Text("Neizdevās ielādēt profila statistiku.", color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { refresh++ }) { Text("Mēģināt vēlreiz") }
    }
}

@Composable
private fun ProfileStat(label: String, value: Long?, modifier: Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value?.toString() ?: "—", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun SelfProfileAction(title: String, subtitle: String, symbol: String, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(symbol, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge) }
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun SelfProfileEditScreen(user: AuthUserDto, passwordMode: Boolean, onBack: () -> Unit, onSaved: (String) -> Unit) {
    var name by remember(user.id) { mutableStateOf(user.username) }
    var email by remember(user.id) { mutableStateOf(user.email) }
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack, enabled = !loading) { Text("← Profils") }
        Text(if (passwordMode) "Mainīt paroli" else "Rediģēt profilu", style = MaterialTheme.typography.headlineSmall)
        if (!passwordMode) {
            OutlinedTextField(name, {name=it}, label={Text("Lietotājvārds")}, singleLine=true, enabled=!loading, modifier=Modifier.fillMaxWidth())
            OutlinedTextField(email, {email=it}, label={Text("E-pasts")}, singleLine=true, enabled=!loading, modifier=Modifier.fillMaxWidth(), keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
        }
        SelfPasswordField("Pašreizējā parole", current, {current=it}, !loading)
        if (passwordMode) {
            SelfPasswordField("Jaunā parole", next, {next=it}, !loading)
            SelfPasswordField("Atkārtojiet jauno paroli", confirm, {confirm=it}, !loading)
            Text("Parolei jāsatur vismaz 12 rakstzīmes.", style=MaterialTheme.typography.bodySmall)
        }
        Text("Pēc saglabāšanas būs jāpieslēdzas vēlreiz.", style=MaterialTheme.typography.bodySmall)
        error?.let { Text(it, color=MaterialTheme.colorScheme.error) }
        Button(onClick = {
            error = when {
                current.isEmpty() -> "Ievadiet pašreizējo paroli."
                passwordMode && next.length < 12 -> "Parolei jāsatur vismaz 12 rakstzīmes."
                passwordMode && next.toByteArray(Charsets.UTF_8).size > 72 -> "Jaunā parole ir pārāk gara."
                passwordMode && next != confirm -> "Paroles nesakrīt."
                passwordMode && next == current -> "Izvēlieties citu paroli."
                !passwordMode && name.trim().length !in 3..100 -> "Lietotājvārdam jābūt 3–100 rakstzīmes garam."
                !passwordMode && (email.trim().length > 255 || !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) -> "Nederīgs e-pasts."
                else -> null
            }
            if (error == null) {
                loading = true
                scope.launch {
                    try {
                        if (passwordMode) ApiClient.authApi.changePassword(SelfPasswordEdit(current,next))
                        else ApiClient.authApi.editProfile(SelfProfileEdit(name.trim(),email.trim(),current))
                        current="";next="";confirm=""
                        onSaved(if (passwordMode) user.email else email.trim())
                    } catch (e: CancellationException) { throw e }
                    catch (e: HttpException) {
                        error = when(e.code()) {
                            400 -> "Pārbaudiet ievadītos datus."
                            401 -> "Sesija beigusies. Pieslēdzieties vēlreiz."
                            403 -> "Nepareiza pašreizējā parole vai nav piekļuves."
                            409 -> "Šis e-pasts jau ir reģistrēts."
                            else -> "Servera kļūda (${e.code()})."
                        }
                    } catch (e: Exception) { error = "Neizdevās savienoties ar serveri." }
                    finally { loading = false }
                }
            }
        }, enabled=!loading, modifier=Modifier.fillMaxWidth()) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth=2.dp)
            else Text("Saglabāt izmaiņas")
        }
    }
}

@Composable
private fun SelfPasswordField(label: String, value: String, change: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(value, change, label={Text(label)}, singleLine=true, enabled=enabled,
        modifier=Modifier.fillMaxWidth(), visualTransformation=PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
}
