package com.example.degvielascenas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class AdminUserItem(val id: Long, val username: String, val email: String, val role: String, val createdAt: String)
data class AdminUserPage(val items: List<AdminUserItem>, val hasNext: Boolean)
data class AdminRoleChange(val role: String, val expectedRole: String, val confirmed: Boolean)
data class AdminUserEdit(val username: String, val email: String, val password: String?)
data class AdminFavoriteItem(val id: Long, val kind: String, val title: String, val detail: String?, val recordedAt: String, val action: String)
data class AdminFavoritePage(val items: List<AdminFavoriteItem>, val hasNext: Boolean)

private fun adminError(e: Exception): String = when ((e as? HttpException)?.code()) {
    400 -> "Pārbaudiet ievadītos datus. Parolei jābūt vismaz 12 rakstzīmēm."
    401 -> "Sesija beigusies. Pieslēdzieties atkārtoti."
    403 -> "Darbība nav atļauta."
    404 -> "Ieraksts nav atrasts."
    409 -> "E-pasts jau tiek izmantots vai kontu nevar mainīt."
    else -> "Neizdevās izpildīt pieprasījumu."
}
private fun adminDate(s: String): String = try { LocalDateTime.parse(s).format(DateTimeFormatter.ofPattern("dd.MM.yyyy • HH:mm:ss")) } catch (_: Exception) { s }

@Composable
fun AdminUsersScreen(viewer: AuthUserDto, onBack: () -> Unit) {
    var selected by remember(viewer.id) { mutableStateOf<AdminUserItem?>(null) }
    var search by remember { mutableStateOf("") }
    var appliedSearch by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }
    var revision by remember { mutableStateOf(0) }
    var create by remember { mutableStateOf(false) }
    var result by remember(appliedSearch, page, revision) { mutableStateOf<AdminUserPage?>(null) }
    var error by remember(appliedSearch, page, revision) { mutableStateOf<String?>(null) }
    BackHandler { if (selected != null) selected = null else onBack() }
    LaunchedEffect(appliedSearch, page, revision) {
        try { result = ApiClient.stationApi.adminUsers(appliedSearch, page) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = adminError(e) }
    }
    val user = selected
    if (user != null) {
        AdminUserDetail(viewer, user, onBack = { selected = null; revision++ }, onChanged = { selected = null; page = 0; revision++ })
        return
    }
    if (create) AdminEditDialog(null, onDismiss = { create = false }, onSaved = { create = false; page = 0; revision++ })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBack) { Text("← Profils") }
            Text("Lietotāju pārvaldība", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Reģistrētie konti", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            OutlinedTextField(search, { search = it }, label = { Text("Vārds vai e-pasts") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { appliedSearch = search.trim(); page = 0; revision++ }, modifier = Modifier.weight(1f)) { Text("Meklēt") }
                Button(onClick = { create = true }, modifier = Modifier.weight(1f)) { Text("+ Jauns konts") }
            }
        }
        if (error != null) item { Text(error.orEmpty(), color = MaterialTheme.colorScheme.error); TextButton(onClick = { revision++ }) { Text("Mēģināt vēlreiz") } }
        else if (result == null) item { CircularProgressIndicator() }
        else if (result?.items.isNullOrEmpty()) item { Text("Lietotāji nav atrasti") }
        else items(result!!.items, key = { it.id }) { u ->
            ElevatedCard(onClick = { selected = u }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { Text(u.username.take(1).uppercase(), style = MaterialTheme.typography.titleLarge) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(u.username, fontWeight = FontWeight.Bold)
                        Text(u.email, style = MaterialTheme.typography.bodySmall)
                        Text(if (u.role == "ADMIN") "Administrators" else "Reģistrēts lietotājs", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                    Text("›")
                }
            }
        }
        if (result != null && (page > 0 || result!!.hasNext)) item { AdminPager(page, result!!.hasNext) { page = it } }
    }
}

@Composable
private fun AdminUserDetail(viewer: AuthUserDto, user: AdminUserItem, onBack: () -> Unit, onChanged: () -> Unit) {
    var history by remember(user.id) { mutableStateOf(false) }
    var edit by remember(user.id) { mutableStateOf(false) }
    var changeRole by remember(user.id) { mutableStateOf(false) }
    var delete by remember(user.id) { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var activity by remember(user.id) { mutableStateOf(false) }
    var page by remember(user.id) { mutableStateOf(0) }
    var revision by remember { mutableStateOf(0) }
    var favorites by remember(user.id, activity, page, revision) { mutableStateOf<AdminFavoritePage?>(null) }
    var error by remember(user.id, activity, page, revision) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler { if (history) history = false else if (!deleting) onBack() }
    LaunchedEffect(user.id, activity, page, revision) {
        try { favorites = if (activity) ApiClient.stationApi.adminFavoriteActivity(user.id, page) else ApiClient.stationApi.adminFavorites(user.id, page) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = adminError(e) }
    }
    if (history) { ProfilePriceHistoryScreen(viewer, onBack = { history = false }, targetUser = user); return }
    if (changeRole) AdminRoleDialog(user, onDismiss = { changeRole = false }, onSaved = { changeRole = false; onChanged() })
    if (edit) AdminEditDialog(user, onDismiss = { edit = false }, onSaved = { edit = false; onChanged() })
    if (delete) AlertDialog(onDismissRequest = { if (!deleting) delete = false }, title = { Text("Dzēst kontu?") },
        text = { Column { Text("Tiks dzēsts konts un tā izlase. Cenu vēsture tiks saglabāta bez autora."); deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) } } },
        confirmButton = { TextButton(enabled = !deleting, onClick = { deleting = true; deleteError = null; scope.launch {
            try { ApiClient.stationApi.adminDelete(user.id); delete = false; onChanged() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { deleteError = adminError(e) }
            finally { deleting = false }
        } }) { Text(if (deleting) "Dzēš..." else "Dzēst", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(enabled = !deleting, onClick = { delete = false }) { Text("Atcelt") } })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBack) { Text("← Lietotāji") }
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(user.username, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(user.email); Text(if (user.role == "ADMIN") "Administrators" else "Reģistrēts lietotājs")
                    Text("Reģistrēts: ${adminDate(user.createdAt)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (user.id != viewer.id && user.role in listOf("REPORTER", "ADMIN")) item {
            OutlinedButton(onClick = { changeRole = true }, modifier = Modifier.fillMaxWidth()) { Text("Mainīt lietotāja lomu") }
        }
        if (user.role == "REPORTER") item {
            Button(onClick = { edit = true }, modifier = Modifier.fillMaxWidth()) { Text("Rediģēt kontu / mainīt paroli") }
            OutlinedButton(onClick = { deleteError = null; delete = true }, modifier = Modifier.fillMaxWidth()) { Text("Dzēst kontu", color = MaterialTheme.colorScheme.error) }
        }
        item {
            ElevatedCard(onClick = { history = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text("Cenu izmaiņu vēsture", fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f)); Text("›") }
            }
            Spacer(Modifier.height(12.dp))
            Text("Izlase", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !activity, onClick = { activity = false; page = 0 }, label = { Text("Pašreizējā") })
                FilterChip(selected = activity, onClick = { activity = true; page = 0 }, label = { Text("Darbību vēsture") })
            }
            TextButton(onClick = { page = 0; revision++ }) { Text("Atjaunot") }
        }
        if (error != null) item { Text(error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        else if (favorites == null) item { CircularProgressIndicator() }
        else if (favorites?.items.isNullOrEmpty()) item { Text("Nav ierakstu") }
        else items(favorites!!.items, key = { "${it.kind}:${it.id}" }) { f ->
            OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(if (f.kind == "STATION") "DUS" else "Akcija", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    Text(f.title, fontWeight = FontWeight.Bold)
                    f.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text(when(f.action) { "ADD" -> "Pievienoja izlasei"; "REMOVE" -> "Izņēma no izlases"; else -> "Pievienots izlasei" }, style = MaterialTheme.typography.bodySmall)
                    Text(adminDate(f.recordedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (favorites != null && (page > 0 || favorites!!.hasNext)) item { AdminPager(page, favorites!!.hasNext) { page = it } }
    }
}

@Composable
private fun AdminPager(page: Int, hasNext: Boolean, onPage: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onPage(page - 1) }, enabled = page > 0) { Text("Iepriekšējā") }
        Text("${page + 1}")
        OutlinedButton(onClick = { onPage(page + 1) }, enabled = hasNext) { Text("Nākamā") }
    }
}

@Composable
private fun AdminEditDialog(user: AdminUserItem?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf(user?.username.orEmpty()) }
    var email by remember { mutableStateOf(user?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val valid = name.trim().length in 3..100 && email.isNotBlank() && email.length <= 255 && password == confirm &&
        ((user != null && password.isEmpty()) || (password.length >= 12 && password.toByteArray(Charsets.UTF_8).size <= 72))
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(if (user == null) "Jauns lietotājs" else "Rediģēt kontu") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Lietotājvārds") }, singleLine = true, enabled = !busy)
            OutlinedTextField(email, { email = it }, label = { Text("E-pasts") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), enabled = !busy)
            OutlinedTextField(password, { password = it }, label = { Text("Jaunā parole") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true, enabled = !busy)
            OutlinedTextField(confirm, { confirm = it }, label = { Text("Atkārtot paroli") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true, enabled = !busy)
            Text(if (user == null) "Vismaz 12 rakstzīmes." else "Atstājiet paroli tukšu, lai to nemainītu. Pēc saglabāšanas sesijas tiks pārtrauktas.", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } }, confirmButton = { TextButton(enabled = valid && !busy, onClick = { busy = true; error = null; scope.launch {
            try {
                val request = AdminUserEdit(name.trim(), email.trim(), password.ifEmpty { null })
                if (user == null) ApiClient.stationApi.adminCreate(request) else ApiClient.stationApi.adminUpdate(user.id, request)
                password = ""; confirm = ""; onSaved()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = adminError(e) }
            finally { busy = false }
        } }) { Text(if (busy) "Saglabā..." else "Saglabāt") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Atcelt") } })
}

@Composable
private fun AdminRoleDialog(user: AdminUserItem, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var role by remember(user.id) { mutableStateOf(user.role) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Mainīt lietotāja lomu") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(user.username, fontWeight = FontWeight.Bold)
            listOf("REPORTER" to "Cenu ziņotājs", "ADMIN" to "Sistēmas pārvaldnieks").forEach { (value, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = role == value, onClick = { role = value }, enabled = !busy)
                    Text(label)
                }
            }
            Text("Pēc lomas maiņas lietotājam būs jāpieslēdzas atkārtoti.", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(enabled = !busy && role != user.role, onClick = {
            busy = true; error = null
            scope.launch {
                try {
                    ApiClient.stationApi.adminChangeRole(user.id, AdminRoleChange(role, user.role, true))
                    onSaved()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = if ((e as? HttpException)?.code() == 409) "Loma jau mainīta vai konts ir aizsargāts. Atjaunojiet sarakstu." else adminError(e) }
                finally { busy = false }
            }
        }) { Text(if (busy) "Saglabā..." else "Apstiprināt") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Atcelt") } }
    )
}
